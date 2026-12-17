package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.mapper.SysConfigMapper;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.utils.RedisUtils;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FIEE
 * @description 针对表【tb_sys_config(全局系统配置表)】的数据库操作Service实现
 */
@Service
public class SysConfigServiceImpl extends ServiceImpl<SysConfigMapper, SysConfig>
        implements SysConfigService {

    private static final String SITE_CONFIG_CACHE_KEY = "blog:site_config";
    private static final String KEY_SITE_STATUS = "siteStatus";
    private static final String KEY_MAINTENANCE_START_TIME = "maintenanceStartTime";
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private RedisUtils redisUtils;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int saveConfigFromMap(Map<String, Object> configForm) {
        // 复制一份可变 Map，避免修改调用方传入的不可变集合
        Map<String, Object> mergedConfig = new LinkedHashMap<>(configForm);

        // 自动维护「进入维护模式的时间点」：
        // 1. 当 siteStatus 切换为 "0"(维护中) 时，若前端未手动指定 maintenanceStartTime，则自动记录当前服务器时间；
        // 2. 当 siteStatus 恢复为 "1"(正常运行) 时，自动清空 maintenanceStartTime，避免残留上次维护时间。
        if (mergedConfig.containsKey(KEY_SITE_STATUS)) {
            String newStatus = mergedConfig.get(KEY_SITE_STATUS) == null
                    ? ""
                    : String.valueOf(mergedConfig.get(KEY_SITE_STATUS)).trim();
            SysConfig oldStatusCfg = this.getOne(new LambdaQueryWrapper<SysConfig>()
                    .eq(SysConfig::getConfigKey, KEY_SITE_STATUS)
                    .last("LIMIT 1"));
            String oldStatus = oldStatusCfg != null ? oldStatusCfg.getConfigValue() : "1";

            if ("0".equals(newStatus)) {
                Object manualStart = mergedConfig.get(KEY_MAINTENANCE_START_TIME);
                boolean hasManualStart = manualStart != null && !String.valueOf(manualStart).trim().isEmpty();
                if (!hasManualStart) {
                    if (!"0".equals(oldStatus)) {
                        mergedConfig.put(KEY_MAINTENANCE_START_TIME, LocalDateTime.now().format(TIME_FORMATTER));
                    } else {
                        SysConfig oldStartCfg = this.getOne(new LambdaQueryWrapper<SysConfig>()
                                .eq(SysConfig::getConfigKey, KEY_MAINTENANCE_START_TIME)
                                .last("LIMIT 1"));
                        if (oldStartCfg == null || oldStartCfg.getConfigValue() == null || oldStartCfg.getConfigValue().trim().isEmpty()) {
                            mergedConfig.put(KEY_MAINTENANCE_START_TIME, LocalDateTime.now().format(TIME_FORMATTER));
                        } else {
                            // 保留数据库已有的维护开始时间，防止被前端表单连带提交的空串覆盖清空
                            mergedConfig.remove(KEY_MAINTENANCE_START_TIME);
                        }
                    }
                }
            } else if ("1".equals(newStatus)) {
                mergedConfig.put(KEY_MAINTENANCE_START_TIME, "");
            }
        }

        List<SysConfig> configList = new ArrayList<>(mergedConfig.size());
        mergedConfig.forEach((key, value) -> {
            SysConfig config = new SysConfig();
            config.setConfigKey(key);
            config.setConfigValue(value == null ? "" : value.toString());
            configList.add(config);
        });

        // 批量保存或更新（依赖 uk_config_key 实现 ON DUPLICATE KEY UPDATE）
        int result = baseMapper.saveOrUpdateBatchConfigs(configList);

        // 事务提交后再清理 Redis 全局配置缓存，防止并发读回填脏数据
        if (result > 0) {
            TransactionAfterCommitUtils.runAfterCommit(() -> redisUtils.delete(SITE_CONFIG_CACHE_KEY));
        }

        return result;
    }
}

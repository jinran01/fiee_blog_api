package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.modules.system.mapper.SysConfigMapper;
import com.fiee.blog.utils.RedisUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
* @author FIEE
* @description 针对表【tb_sys_config(全局系统配置表)】的数据库操作Service实现
* @createDate 2026-06-21 20:13:00
*/
@Service
public class SysConfigServiceImpl extends ServiceImpl<SysConfigMapper, SysConfig>
    implements SysConfigService{

    @Autowired
    private RedisUtils redisUtils;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int saveConfigFromMap(Map<String, Object> configForm) {
        List<SysConfig> configList = new ArrayList<>();

        // 1. 遍历前端 Map，将其转换为多行数据库实体
        configForm.forEach((key, value) -> {
            SysConfig config = new SysConfig();
            config.setConfigKey(key);
            // 统一转成字符串存入数据库（防止 Null 崩溃）
            config.setConfigValue(value == null ? "" : value.toString());
            configList.add(config);
        });

        // 2. 🎯 批量保存或更新
        // 因为我们在数据库建了 UNIQUE KEY `uk_config_key` (`config_key`)
        // MyBatis-Plus 会自动判定：如果 config_key 已存在就执行 UPDATE，不存在就执行 INSERT
        int result = baseMapper.saveOrUpdateBatchConfigs(configList);

        // 3. 🚀 关键：更新成功后，清理或刷新 Redis 中的全局网站配置缓存
        if (result > 0) {
             redisUtils.delete("blog:site_config");
        }

        return result;
    }
}





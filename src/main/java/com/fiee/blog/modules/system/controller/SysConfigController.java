package com.fiee.blog.modules.system.controller;


import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.utils.RedisUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class SysConfigController {

    @Autowired
    private SysConfigService sysConfigService;
    @Autowired
    private RedisUtils redisUtils;

    /**
     * 🎯 核心端点：首页加载时，批量拉取全站核心配置字典线槽
     */
    @Operation(summary = "前台获取站点配置信息")
    @GetMapping("/public/config/all")
    public Result<Map<String, String>> getAllSysConfigs() {
        Object object = redisUtils.get("blog:site_config");
        Map<String, String> configMap = new HashMap<>();
        if (object == null) {
            List<SysConfig> sysConfigs = sysConfigService.list();
            for (SysConfig sysConfig : sysConfigs) {
                configMap.put(sysConfig.getConfigKey(), sysConfig.getConfigValue());
            }
            redisUtils.set("blog:site_config", configMap);
        }else {
            configMap = (Map<String, String>) object;
        }
//        Map<String, String> configMap = new HashMap<>();
//        List<SysConfig> sysConfigs = sysConfigService.list();
//        for (SysConfig sysConfig : sysConfigs) {
//            configMap.put(sysConfig.getConfigKey(), sysConfig.getConfigValue());
//        }
        return Result.success(configMap);
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log(value = "保存前台配置信息")
    @Operation(summary = "保存前台配置信息")
    @PostMapping("/config/save")
    public Result<Integer> saveSiteConfig(@RequestBody Map<String, Object> configForm) {
        if (configForm == null || configForm.isEmpty()) {
            return Result.success(0);
        }

        // 调用业务层批量保存
        int isSuccess = sysConfigService.saveConfigFromMap(configForm);
        return Result.success(isSuccess);
    }
}

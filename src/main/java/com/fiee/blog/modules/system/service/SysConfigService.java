package com.fiee.blog.modules.system.service;

import com.fiee.blog.modules.system.entity.SysConfig;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.Map;

/**
* @author FIEE
* @description 针对表【tb_sys_config(全局系统配置表)】的数据库操作Service
* @createDate 2026-06-21 20:13:00
*/
public interface SysConfigService extends IService<SysConfig> {
    int saveConfigFromMap(Map<String, Object> configForm);
}

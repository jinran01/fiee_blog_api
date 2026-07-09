package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.SysConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_sys_config(全局系统配置表)】的数据库操作Mapper
* @createDate 2026-06-21 20:13:00
* @Entity com.fiee.blog.modules.system.entity.SysConfig
*/
public interface SysConfigMapper extends BaseMapper<SysConfig> {
    // 🎯 关键：在这里加上 @Param("list") 显式指定名称
    int saveOrUpdateBatchConfigs(@Param("list") List<SysConfig> list);
}





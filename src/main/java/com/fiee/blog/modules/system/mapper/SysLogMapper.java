package com.fiee.blog.modules.system.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.system.entity.SysLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.system.param.SysLogQueryParam;
import org.apache.ibatis.annotations.Param;

/**
* @author FIEE
* @description 针对表【tb_sys_log(系统操作日志表)】的数据库操作Mapper
* @createDate 2026-06-16 23:32:18
* @Entity com.fiee.blog.modules.system.entity.SysLog
*/
public interface SysLogMapper extends BaseMapper<SysLog> {
    /**
     * 自定义多条件分页查询系统日志
     * MyBatis-Plus 分页插件会自动拦截首个 IPage 参数的方法并处理分页与总条数计算
     *
     * @param page       分页对象
     * @param queryParam 过滤筛选条件
     * @return 分页结果集
     */
    IPage<SysLog> selectLogPage(IPage<SysLog> page, @Param("param") SysLogQueryParam queryParam);
}





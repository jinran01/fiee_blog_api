package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.config.AsyncConfig;
import com.fiee.blog.modules.system.entity.SysLog;
import com.fiee.blog.modules.system.param.SysLogQueryParam;
import com.fiee.blog.modules.system.service.SysLogService;
import com.fiee.blog.modules.system.mapper.SysLogMapper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_sys_log(系统操作日志表)】的数据库操作Service实现
* @createDate 2026-06-16 23:32:18
*/
@Service
public class SysLogServiceImpl extends ServiceImpl<SysLogMapper, SysLog>
    implements SysLogService{
    /**
     * 异步保存操作。
     * 使用 @Async 注解使其由 Spring 异步线程池执行，不占用主业务线程，提高吞吐量。
     */
    @Async(AsyncConfig.BLOG_ASYNC_EXECUTOR)
    @Override
    public void saveLogAsync(SysLog sysLog) {
        this.save(sysLog);
    }


    /**
     * 分页及多条件复合筛选实现
     */
    @Override
    public IPage<SysLog> getLogPage(SysLogQueryParam queryParam) {
        // 1. 利用 BasePageParam 提供的方法直接构建分页对象
        Page<SysLog> page = queryParam.buildPage();

        // 2. 直接调用 Mapper 层的查询 SQL
        // MyBatis-Plus 分页插件会自动拦截该方法并处理分页参数
        return baseMapper.selectLogPage(page, queryParam);
    }

    /**
     * 批量删除
     */
    @Override
    public void deleteBatchByIds(List<Long> ids) {
        if (ids != null && !ids.isEmpty()) {
            this.removeByIds(ids);
        }
    }

    /**
     * 清空全部日志
     */
    @Override
    public void cleanAllLogs() {
        this.getBaseMapper().delete(null);
    }
}





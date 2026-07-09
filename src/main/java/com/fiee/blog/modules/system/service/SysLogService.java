package com.fiee.blog.modules.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.system.entity.SysLog;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.param.SysLogQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_sys_log(系统操作日志表)】的数据库操作Service
* @createDate 2026-06-16 23:32:18
*/
public interface SysLogService extends IService<SysLog> {
    /**
     * 异步保存系统操作日志
     *
     * @param sysLog 日志实体
     */
    void saveLogAsync(SysLog sysLog);

    /**
     * 查询日志列表
     * @param queryParam
     * @return
     */
    IPage<SysLog> getLogPage(SysLogQueryParam queryParam);

    /**
     * 日志多选删除
     * @param ids
     */
    void deleteBatchByIds(List<Long> ids);

    /**
     * 清空日志
     */
    void cleanAllLogs();
}

package com.fiee.blog.modules.system.service;

import com.fiee.blog.modules.system.entity.VisitLog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
* @author FIEE
* @description 针对表【tb_visit_log(访客记录表)】的数据库操作Service
* @createDate 2026-06-28 23:41:12
*/
public interface VisitLogService extends IService<VisitLog> {
    void saveVisitLogAsync(String ip, String province);
}

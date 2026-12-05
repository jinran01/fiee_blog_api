package com.fiee.blog.modules.system.service;

import com.fiee.blog.modules.system.model.vo.DashboardStatsVO;
import com.fiee.blog.modules.system.model.vo.TodoSummaryVO;

public interface DashboardService {
    DashboardStatsVO getGlobalStats();

    /**
     * 聚合统计后台当前待处理的审核事项数量（供顶部待办小铃铛使用）
     */
    TodoSummaryVO getTodoSummary();
}

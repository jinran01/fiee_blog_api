package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.vo.TodoSummaryVO;
import com.fiee.blog.modules.system.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台顶部待办小铃铛接口
 */
@Tag(name = "待办中心", description = "聚合统计后台当前待处理的审核事项数量")
@RestController
@RequestMapping("/api/v1/sys/todo")
public class TodoController {

    @Autowired
    private DashboardService dashboardService;

    @Operation(summary = "获取待办审核汇总", description = "聚合统计待审核评论、待审核友链等数量，供后台顶部小铃铛展示")
    @GetMapping("/summary")
    public Result<TodoSummaryVO> getTodoSummary() {
        return Result.success(dashboardService.getTodoSummary());
    }
}

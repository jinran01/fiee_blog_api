package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.result.Result;


import com.fiee.blog.modules.system.model.vo.DashboardStatsVO;
import com.fiee.blog.modules.system.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 控制台仪表盘接口
 */
@Tag(name = "仪表盘管理", description = "提供后台首页各项统计指标及图表数据")
@RestController
@RequestMapping("/api/v1/sys/dashboard")
public class DashboardController {

    @Autowired
    private DashboardService dashboardService;

    @Operation(summary = "获取首页全量统计数据")
    @GetMapping("/statistics")
    public Result<DashboardStatsVO> getDashboardStatistics() {
        DashboardStatsVO statsVO = dashboardService.getGlobalStats();
        return Result.success(statsVO);
    }
}
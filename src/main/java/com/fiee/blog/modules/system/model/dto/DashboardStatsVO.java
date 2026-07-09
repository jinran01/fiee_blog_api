package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;
import java.util.Map;

/**
 * 后台首页大屏统计数据对象
 */
@Data
@Schema(description = "系统仪表盘统计数据汇总")
public class DashboardStatsVO {

    @Schema(description = "核心指标数据")
    private Metrics metrics;

    @Schema(description = "近七天发布趋势统计")
    private List<Map<String, Object>> publishTrend;

    @Schema(description = "分类占比统计")
    private List<Map<String, Object>> categoryDistribution;

    @Schema(description = "最近发布的5篇文章")
    private List<Map<String, Object>> recentArticles;

    @Data
    public static class Metrics {
        private Long articleCount;
        private Long viewCount;
        private Long commentCount;
        private Long userCount;
        // 环比增长百分比 (模拟值)
        private String articleGrowth;
        private String viewGrowth;
    }
}
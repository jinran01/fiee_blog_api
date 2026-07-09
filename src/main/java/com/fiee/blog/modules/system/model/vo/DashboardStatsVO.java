package com.fiee.blog.modules.system.model.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class DashboardStatsVO {

    // 1. 核心指标卡片数据
    private MetricsVO metrics;

    // 2. 图表趋势数据 (近七天)
    private TrendVO trendData;

    // 3. 分类占比数据 (饼图)
    private List<StatItemVO> categoryData;

    // 4. 访客地域分布 (地图与排行榜)
    private List<StatItemVO> visitorData;

    // 5. 最近发布的文章列表
    private List<RecentArticleVO> recentArticles;

    /* ================= 内部嵌套类定义 ================= */

    @Data
    public static class MetricsVO {
        private Integer articleCount;  // 文章总数
        private Integer viewCount;     // 全站访问
        private Integer commentCount;  // 累计评论
        private Integer userCount;     // 活跃用户
    }

    @Data
    public static class TrendVO {
        private List<String> dates;          // X轴日期集合: ["Mon", "Tue"...]
        private List<Integer> publishCounts; // 文章发布数线
        private List<Integer> viewCounts;    // 页面浏览数线
    }

    @Data
    public static class StatItemVO {
        private String name;   // 分类名称 或 省份名称
        private Integer value; // 数量
    }

    @Data
    public static class RecentArticleVO {
        private Long id;
        private String title;    // 文章标题
        private String category; // 分类
        private Integer views;   // 阅读量
        private String time;      // 前端真正展示的时间字符串（如："2小时前"）

        // 🎯 核心改动：专门加一个字段用来接收 XML 查出来的原始时间
        @JsonIgnore // 👈 阻止该字段序列化给前端
        private LocalDateTime createTime;
    }
}
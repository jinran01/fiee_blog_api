package com.fiee.blog.cron;


import com.fiee.blog.modules.article.service.ArticleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 📡 数据中枢高可用定时落地计划
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class MetricsSyncTask {
    @Autowired
    private ArticleService articleService;

    /**
     * 🕒 定时执行：每隔 30 分钟触发一次落库变档
     * "0 0/30 * * * ?" 是标准的 Cron 表达式
     * 如果你测试阶段想看效果，可以改成 "0 0/1 * * * ?" (每1分钟刷一次) 观察日志
     */
    @Scheduled(cron = "0 */30 * * * ?")
    public void executeMetricsSync() {
        try {
            // 调用服务层核心落库解算线槽
            articleService.syncMetricsCacheToDatabase();
        } catch (Exception e) {
            log.error("🚨 [数据持久化异常]：执行定时数据落库时中枢发生崩溃中断", e);
        }
    }
}
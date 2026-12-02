package com.fiee.blog.cron;

import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 📡 数据中枢高可用定时落地计划
 * 配合 Redis 轻量级分布式锁，确保多实例集群部署时同一周期内仅有一个节点执行指标刷库。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class MetricsSyncTask {

    /**
     * 分布式锁自动过期时间（秒）：5 分钟兜底，防止节点异常宕机导致锁永久无法释放
     */
    private static final long LOCK_TTL_SECONDS = 300L;

    private final ArticleService articleService;
    private final RedisUtils redisUtils;

    /**
     * 🕒 定时执行：每隔 30 分钟触发一次增量指标落库
     */
    @Scheduled(cron = "0 */30 * * * ?")
    public void executeMetricsSync() {
        // 为本次任务生成唯一锁持有者凭证，供解锁 Lua 脚本校验归属，防止误删其他实例的锁
        String lockToken = UUID.randomUUID().toString();
        boolean locked = redisUtils.tryLock(CommonConstants.Redis.METRICS_SYNC_LOCK_KEY, lockToken, LOCK_TTL_SECONDS);
        if (!locked) {
            log.info("⏭️ [定时落库跳过] 已有其他节点持有分布式锁，本次周期跳过执行");
            return;
        }

        try {
            // 调用服务层基于“脏文章集合”的增量落库方法
            articleService.syncMetricsCacheToDatabase();
        } catch (Exception e) {
            log.error("🚨 [数据持久化异常]：执行定时数据落库时发生异常", e);
        } finally {
            // 原子校验 token 并释放分布式锁
            redisUtils.unlock(CommonConstants.Redis.METRICS_SYNC_LOCK_KEY, lockToken);
        }
    }
}

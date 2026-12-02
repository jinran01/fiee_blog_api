package com.fiee.blog.utils;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 事务提交后回调工具类
 * 用于解耦“MySQL 事务提交”与“MQ 消息投递 / 外部通知”：
 * - 若当前线程处于活跃事务中，则延迟到数据库事务真正 COMMIT 成功后执行回调，
 *   防止事务回滚却发出幽灵消息，或消费者提前执行读不到尚未提交的数据；
 * - 若当前无活跃事务，则立即同步执行。
 */
public final class TransactionAfterCommitUtils {

    private TransactionAfterCommitUtils() {
    }

    /**
     * 在当前事务提交成功后执行指定动作；无事务时立即执行
     */
    public static void runAfterCommit(Runnable action) {
        if (action == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}

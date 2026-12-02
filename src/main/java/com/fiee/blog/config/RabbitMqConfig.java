package com.fiee.blog.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 交换机、队列与死信队列（DLX / DLQ）统一配置
 *
 * 可靠性闭环说明：
 * 1. 所有业务队列均绑定统一的死信交换机（blog.dlx.exchange）与死信队列（blog.dlq.queue）；
 * 2. 消费者处理失败抛出异常后，Spring AMQP 按配置执行本地退避重试（默认 3 次）；
 * 3. 重试仍全部失败时，消息被拒绝（requeue = false）并自动路由至死信队列，避免消息静默丢失或无限死循环。
 *
 * ⚠️ 运维提示：RabbitMQ 不允许原地修改已存在队列的死信参数（x-dead-letter-exchange），
 * 首次上线本改动前，请在 RabbitMQ 控制台删除旧的 5 个业务队列，启动应用后会自动按新参数重建。
 */
@Configuration
public class RabbitMqConfig {

    // ==================== 0. 统一死信交换机与死信队列（DLX / DLQ） ====================
    public static final String DLX_EXCHANGE = "blog.dlx.exchange";
    public static final String DLQ_QUEUE = "blog.dlq.queue";
    public static final String DLQ_ROUTING_KEY = "blog.dlq.routing";

    // ==================== 1. 统一邮件广播信道（共用一个 Exchange） ====================
    public static final String MAIL_EXCHANGE = "blog.mail.exchange";

    // 验证码队列（高优先级，独立隔离）
    public static final String MAIL_CODE_QUEUE = "blog.mail.code.queue";
    public static final String MAIL_CODE_ROUTING_KEY = "blog.mail.code.routing";

    // 友链申请
    public static final String LINK_MAIL_QUEUE = "blog.mail.link.queue";
    public static final String LINK_MAIL_ROUTING_KEY = "blog.mail.link.routing";

    // 友链审核
    public static final String LINK_APPROVE_QUEUE = "blog.mail.link.approve.queue";
    public static final String LINK_APPROVE_ROUTING_KEY = "blog.mail.link.approve.routing";

    // 评论/回复通知队列
    public static final String COMMENT_MAIL_QUEUE = "blog.mail.comment.queue";
    public static final String COMMENT_MAIL_ROUTING_KEY = "blog.mail.comment.routing";

    // ==================== 2. 搜索索引信道（保持独立） ====================
    public static final String ARTICLE_SEARCH_QUEUE = "article.search.queue";
    public static final String ARTICLE_SEARCH_EXCHANGE = "article.search.exchange";
    public static final String ARTICLE_SEARCH_ROUTING_KEY = "article.search.routing.key";

    // 统一消息转换器：发/收消息自动转 JSON
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    // ==================== ☠️ 声明并绑定：死信交换机与死信队列 ====================
    @Bean
    public DirectExchange dlxExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue dlqQueue() {
        return QueueBuilder.durable(DLQ_QUEUE).build();
    }

    @Bean
    public Binding bindingDlq() {
        return BindingBuilder.bind(dlqQueue()).to(dlxExchange()).with(DLQ_ROUTING_KEY);
    }

    // ==================== 🛠️ 声明两大核心业务交换机 ====================
    @Bean
    public DirectExchange mailExchange() {
        return new DirectExchange(MAIL_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange articleSyncExchange() {
        return new DirectExchange(ARTICLE_SEARCH_EXCHANGE, true, false);
    }

    /**
     * 辅助方法：构建持久化且绑定了统一死信交换机的业务队列
     */
    private Queue buildDurableQueueWithDlx(String queueName) {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(DLX_EXCHANGE)
                .deadLetterRoutingKey(DLQ_ROUTING_KEY)
                .build();
    }

    // ==================== ✉️ 声明并绑定：邮件相关队列（均接入 DLX） ====================
    @Bean
    public Queue mailCodeQueue() {
        return buildDurableQueueWithDlx(MAIL_CODE_QUEUE);
    }

    @Bean
    public Binding bindingMailCode() {
        return BindingBuilder.bind(mailCodeQueue()).to(mailExchange()).with(MAIL_CODE_ROUTING_KEY);
    }

    @Bean
    public Queue linkMailQueue() {
        return buildDurableQueueWithDlx(LINK_MAIL_QUEUE);
    }

    @Bean
    public Binding bindingLinkMail() {
        return BindingBuilder.bind(linkMailQueue()).to(mailExchange()).with(LINK_MAIL_ROUTING_KEY);
    }

    @Bean
    public Queue linkApproveQueue() {
        return buildDurableQueueWithDlx(LINK_APPROVE_QUEUE);
    }

    @Bean
    public Binding bindingLinkApprove() {
        return BindingBuilder.bind(linkApproveQueue()).to(mailExchange()).with(LINK_APPROVE_ROUTING_KEY);
    }

    @Bean
    public Queue commentMailQueue() {
        return buildDurableQueueWithDlx(COMMENT_MAIL_QUEUE);
    }

    @Bean
    public Binding bindingCommentMail() {
        return BindingBuilder.bind(commentMailQueue()).to(mailExchange()).with(COMMENT_MAIL_ROUTING_KEY);
    }

    // ==================== 🔍 声明并绑定：ES 索引队列（接入 DLX） ====================
    @Bean
    public Queue articleSyncQueue() {
        return buildDurableQueueWithDlx(ARTICLE_SEARCH_QUEUE);
    }

    @Bean
    public Binding bindingArticleSync() {
        return BindingBuilder.bind(articleSyncQueue()).to(articleSyncExchange()).with(ARTICLE_SEARCH_ROUTING_KEY);
    }
}

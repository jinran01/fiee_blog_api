package com.fiee.blog.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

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


    // 统一消息转换器：发听消息自动转 JSON
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    // ==================== 🛠️ 声明两大核心交换机 ====================
    @Bean
    public DirectExchange mailExchange() {
        return new DirectExchange(MAIL_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange articleSyncExchange() {
        return new DirectExchange(ARTICLE_SEARCH_EXCHANGE, true, false);
    }

    // ==================== ✉️ 声明并绑定：邮件相关队列 ====================
    @Bean
    public Queue mailCodeQueue() {
        return new Queue(MAIL_CODE_QUEUE, true);
    }
    @Bean
    public Binding bindingMailCode() {
        return BindingBuilder.bind(mailCodeQueue()).to(mailExchange()).with(MAIL_CODE_ROUTING_KEY);
    }

    @Bean
    public Queue linkMailQueue() {
        return new Queue(LINK_MAIL_QUEUE, true);
    }
    @Bean
    public Binding bindingLinkMail() {
        return BindingBuilder.bind(linkMailQueue()).to(mailExchange()).with(LINK_MAIL_ROUTING_KEY);
    }
    // 绑定审核队列
    @Bean
    public Queue linkApproveQueue() {
        return new Queue(LINK_APPROVE_QUEUE, true);
    }
    @Bean
    public Binding bindingLinkApprove() {
        return BindingBuilder.bind(linkApproveQueue()).to(mailExchange()).with(LINK_APPROVE_ROUTING_KEY);
    }

    @Bean
    public Queue commentMailQueue() {
        return new Queue(COMMENT_MAIL_QUEUE, true);
    }
    @Bean
    public Binding bindingCommentMail() {
        return BindingBuilder.bind(commentMailQueue()).to(mailExchange()).with(COMMENT_MAIL_ROUTING_KEY);
    }

    // ==================== 🔍 声明并绑定：ES 索引队列 ====================
    @Bean
    public Queue articleSyncQueue() {
        return new Queue(ARTICLE_SEARCH_QUEUE, true);
    }
    @Bean
    public Binding bindingArticleSync() {
        return BindingBuilder.bind(articleSyncQueue()).to(articleSyncExchange()).with(ARTICLE_SEARCH_ROUTING_KEY);
    }
}
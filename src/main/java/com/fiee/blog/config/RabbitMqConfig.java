package com.fiee.blog.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    // 后台审核友链邮箱通知
    public static final String LINK_APPROVE_QUEUE = "link.approve.queue";
    public static final String LINK_APPROVE_EXCHANGE = "link.approve.exchange";
    public static final String LINK_APPROVE_ROUTING_KEY = "link.approve.routing";

    // 前台友链申请邮箱通知站长
    public static final String LINK_APPLY_EXCHANGE = "link.apply.exchange";
    public static final String LINK_APPLY_QUEUE = "link.apply.queue";
    public static final String LINK_APPLY_ROUTING_KEY = "link.apply.routing";

    //  2. 独占追加：高保真 HTML 邮件验证码发送信道线槽
    public static final String MAIL_CODE_QUEUE = "blog.mail.code.queue";
    public static final String MAIL_CODE_EXCHANGE = "blog.mail.code.exchange";
    public static final String MAIL_CODE_ROUTING_KEY = "blog.mail.code.routing";

    // 3. 独占追加：文章异步存入es
    public static final String ARTICLE_SEARCH_QUEUE = "article.search.queue";
    public static final String ARTICLE_SEARCH_EXCHANGE = "article.search.exchange";
    public static final String ARTICLE_SEARCH_ROUTING_KEY = "article.search.routing.key";

    /**
     * 核心破局点：注入 Jackson2JsonMessageConverter
     * 告诉 Spring Boot 无论是发消息还是听消息，一律自动转成 JSON 字符串传输
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
    @Bean
    public Queue approveQueue() {
        return new Queue(LINK_APPROVE_QUEUE, true); // true 代表消息持久化
    }

    @Bean
    public DirectExchange approveExchange() {
        return new DirectExchange(LINK_APPROVE_EXCHANGE);
    }

    @Bean
    public Binding bindingApprove() {
        return BindingBuilder.bind(approveQueue()).to(approveExchange()).with(LINK_APPROVE_ROUTING_KEY);
    }

    // ==================== 🎯 独占追加：邮件队列安全绑定线槽 ====================
    @Bean
    public Queue mailCodeQueue() {
        return new Queue(MAIL_CODE_QUEUE, true); // 开启消息物理持久化
    }
    @Bean
    public DirectExchange mailCodeExchange() {
        return new DirectExchange(MAIL_CODE_EXCHANGE, true, false);
    }
    @Bean
    public Binding bindingMailCode() {
        return BindingBuilder.bind(mailCodeQueue()).to(mailCodeExchange()).with(MAIL_CODE_ROUTING_KEY);
    }
    @Bean
    public Queue articleSyncQueue() {
        return new Queue(ARTICLE_SEARCH_QUEUE, true); // 开启持久化
    }

    @Bean
    public DirectExchange articleSyncExchange() {
        return new DirectExchange(ARTICLE_SEARCH_EXCHANGE, true, false);
    }

    @Bean
    public Binding bindingArticleSync() {
        return BindingBuilder.bind(articleSyncQueue())
                .to(articleSyncExchange())
                .with(ARTICLE_SEARCH_ROUTING_KEY);
    }

    @Bean
    public DirectExchange linkExchange() {
        return new DirectExchange(LINK_APPLY_EXCHANGE, true, false);
    }

    @Bean
    public Queue linkApplyQueue() {
        return new Queue(LINK_APPLY_QUEUE, true);
    }

    @Bean
    public Binding bindingLinkApply() {
        return BindingBuilder.bind(linkApplyQueue()).to(linkExchange()).with(LINK_APPLY_ROUTING_KEY);
    }
}
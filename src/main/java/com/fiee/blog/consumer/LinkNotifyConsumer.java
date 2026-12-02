package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.system.entity.FriendLink;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * 友链申请通知站长邮件消费者
 */
@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.LINK_MAIL_QUEUE, concurrency = "1")
public class LinkNotifyConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @RabbitHandler
    public void handleLinkApplyNotification(FriendLink friendLink) {
        if (friendLink == null) {
            log.warn("⚠️ [友链申请邮件消费者] 收到空消息，直接丢弃");
            return;
        }
        if (mailSender == null) {
            log.error("🚨 [友链申请邮件消费者] JavaMailSender 未配置，无法发送通知邮件");
            throw new IllegalStateException("JavaMailSender 未初始化");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Fiee's Blog");
            helper.setTo("260043270@qq.com");
            helper.setSubject("提醒：收到新的友链加入申请！");

            Context context = new Context();
            context.setVariable("linkName", friendLink.getLinkName());
            context.setVariable("linkUrl", friendLink.getLinkUrl());
            context.setVariable("linkIntro", friendLink.getLinkIntro());

            String htmlContent = templateEngine.process("link_apply_template", context);
            helper.setText(htmlContent, true);
            mailSender.send(message);
        } catch (Exception e) {
            // 抛出异常触发 MQ 重试，重试耗尽后自动进入死信队列 blog.dlq.queue
            log.error("❌ [友链申请邮件消费者] 邮件投递失败，将触发 MQ 重试，友链名称: {}", friendLink.getLinkName(), e);
            throw new RuntimeException("友链申请邮件投递失败: " + friendLink.getLinkName(), e);
        }
    }
}

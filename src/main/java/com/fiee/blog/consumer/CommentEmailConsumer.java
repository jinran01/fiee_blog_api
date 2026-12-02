package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.article.model.dto.CommentEmailMsgDTO;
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
 * 评论/回复邮件通知异步消费者
 */
@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.COMMENT_MAIL_QUEUE)
public class CommentEmailConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @RabbitHandler
    public void processCommentEmail(CommentEmailMsgDTO message) {
        if (message == null || message.getToEmail() == null || message.getToEmail().isBlank()) {
            log.warn("⚠️ [评论邮件消费者] 收到空消息或缺少收件人邮箱，直接丢弃");
            return;
        }
        if (mailSender == null) {
            log.error("🚨 [评论邮件消费者] JavaMailSender 未配置，无法发送评论通知邮件");
            throw new IllegalStateException("JavaMailSender 未初始化");
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(fromEmail, "Fiee's Blog");
            helper.setTo(message.getToEmail());
            helper.setSubject(message.getSubject());

            Context context = new Context();
            context.setVariable("title", message.getTitle());
            context.setVariable("greeting", message.getGreeting());
            context.setVariable("intro", message.getIntro());
            context.setVariable("parentAuthor", message.getParentAuthor());
            context.setVariable("parentContent", message.getParentContent());
            context.setVariable("activeAuthor", message.getActiveAuthor());
            context.setVariable("activeContent", message.getActiveContent());
            context.setVariable("articleUrl", message.getArticleUrl());

            String htmlContent = templateEngine.process("comment_notice", context);
            helper.setText(htmlContent, true);
            mailSender.send(mimeMessage);
        } catch (Exception e) {
            // 抛出异常触发 MQ 重试，重试耗尽后自动进入死信队列 blog.dlq.queue
            log.error("❌ [评论邮件消费者] 邮件渲染或发送失败，将触发 MQ 重试，目标邮箱: {}", message.getToEmail(), e);
            throw new RuntimeException("评论通知邮件发送失败: " + message.getToEmail(), e);
        }
    }
}

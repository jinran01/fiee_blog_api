package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.system.model.dto.LinkApproveMessage;
import com.fiee.blog.utils.MailTemplateUtil;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * 友链审核结果邮件通知消费者
 */
@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.LINK_APPROVE_QUEUE, concurrency = "1")
public class MailApproveConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @RabbitHandler
    public void receiveMessage(LinkApproveMessage msg) {
        if (msg == null || msg.getEmail() == null || msg.getEmail().isBlank()) {
            log.warn("⚠️ [友链审核邮件消费者] 收到空消息或缺少收件人邮箱，直接丢弃");
            return;
        }
        if (mailSender == null) {
            log.error("🚨 [友链审核邮件消费者] JavaMailSender 未配置，无法发送审核通知邮件");
            throw new IllegalStateException("JavaMailSender 未初始化");
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(fromEmail, "Fiee's Blog");
            helper.setTo(msg.getEmail());

            if (msg.getStatus() == 1) {
                helper.setSubject("🎉 您的友情链接申请已审核通过！");
            } else if (msg.getStatus() == 2) {
                helper.setSubject("⚠️ 您的友情链接申请未通过通知");
            } else {
                helper.setSubject("⚠️ 您的友情链接信息同步修改通知");
            }

            String htmlContent = MailTemplateUtil.buildLinkApproveHtml(msg.getLinkName(), msg.getStatus(), msg.getReason());
            helper.setText(htmlContent, true);
            mailSender.send(mimeMessage);
        } catch (Exception e) {
            // 抛出异常触发 MQ 重试，重试耗尽后自动进入死信队列 blog.dlq.queue
            log.error("❌ [友链审核邮件消费者] 邮件发送失败，将触发 MQ 重试，目标邮箱: {}", msg.getEmail(), e);
            throw new RuntimeException("友链审核邮件发送失败: " + msg.getEmail(), e);
        }
    }
}

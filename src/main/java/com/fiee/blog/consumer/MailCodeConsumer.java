package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Map;

/**
 * 邮箱验证码异步发信消费者
 */
@Slf4j
@Component
public class MailCodeConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String fromEmail;

    /**
     * 听取并处理验证码发信队列消息
     *
     * @param messagePayload 由 RabbitMQ 传输过来的包含 email 和 code 的 JSON 映射
     */
    @RabbitListener(queues = RabbitMqConfig.MAIL_CODE_QUEUE, concurrency = "1")
    public void consumeMailCodeMessage(Map<String, String> messagePayload) {
        if (messagePayload == null || !messagePayload.containsKey("email") || !messagePayload.containsKey("code")) {
            log.warn("🚨 [验证码邮件消费者] 收到无效的空消息或缺少 email/code 字段，直接丢弃");
            return;
        }
        if (mailSender == null) {
            log.error("🚨 [验证码邮件消费者] JavaMailSender 未配置，无法发送验证码邮件");
            throw new IllegalStateException("JavaMailSender 未初始化");
        }

        String email = messagePayload.get("email");
        String code = messagePayload.get("code");

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(fromEmail, "Fiee's Blog");
            helper.setTo(email);
            helper.setSubject("【Fiee's Blog】安全验证码凭证");

            Context context = new Context();
            context.setVariable("code", code);
            String htmlContent = templateEngine.process("mail_template", context);

            helper.setText(htmlContent, true);
            mailSender.send(mimeMessage);
        } catch (Exception mailErr) {
            // 抛出异常触发 MQ 重试；重试耗尽后自动转入死信队列 blog.dlq.queue 便于排查
            log.error("🚨 [验证码邮件消费者] 邮件发送失败，将触发 MQ 重试，目标邮箱: {}", email, mailErr);
            throw new RuntimeException("验证码邮件发送失败: " + email, mailErr);
        }
    }
}

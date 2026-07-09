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
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.LINK_APPROVE_QUEUE) // 🎯 监听目标队列
public class MailConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail; // 从 yml 中读取发件人

    @RabbitHandler
    public void receiveMessage(LinkApproveMessage msg) {
        log.info("📥 [MQ消费者] 接收到友链审批邮件任务，目标邮箱: {}, 网站: {}", msg.getEmail(), msg.getLinkName());

        try {
            // 🎯 1. 创建高级 MimeMessage 邮件对象
            MimeMessage mimeMessage = mailSender.createMimeMessage();

            // 🎯 2. 使用 Helper 辅助工具，第二个参数传 true 代表接下来要处理多部件/HTML 邮件
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(fromEmail);
            helper.setTo(msg.getEmail());

            // 3. 动态拟定邮件主题
            if (msg.getStatus() == 1) {
                helper.setSubject("🎉 您的友情链接申请已审核通过！");
            } else {
                helper.setSubject("⚠️ 您的友情链接申请未通过通知");
            }

            // 🎯 4. 核心渲染：调用 HTML 模板工具类动态拼装漂亮的响应式网页
            String htmlContent = MailTemplateUtil.buildLinkApproveHtml(msg.getLinkName(), msg.getStatus(), msg.getReason());

            // 🎯 5. 写入内容，第二个参数必须设为 true，否则邮件客户端会把 HTML 源码当文本直接打印出来
            helper.setText(htmlContent, true);

            // 6. 优雅发射
            mailSender.send(mimeMessage);
            log.info("✉️ [MQ消费者] 精美 HTML 邮件已成功投递至: {}", msg.getEmail());

        } catch (Exception e) {
            log.error("❌ [MQ消费者] 发送精美 HTML 邮件发生致命崩溃！错误原因: ", e);
        }
    }
}
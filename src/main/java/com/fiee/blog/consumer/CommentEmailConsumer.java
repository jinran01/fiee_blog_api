package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;

import com.fiee.blog.modules.article.model.dto.CommentEmailMsgDTO;
import jakarta.mail.internet.MimeMessage;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Component
@RabbitListener(queues = RabbitMqConfig.COMMENT_MAIL_QUEUE)
public class CommentEmailConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine; // Thymeleaf 模板引擎组件

    @Value("${spring.mail.username}")
    private String fromEmail;

    @RabbitHandler
    public void processCommentEmail(CommentEmailMsgDTO message) {
        try {
            // 1. 创建用于发送 HTML 的 MimeMessage
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(fromEmail,"Fiee's Blog");
            helper.setTo(message.getToEmail());
            helper.setSubject(message.getSubject());

            // 2. 将 DTO 的数据填充进 Thymeleaf 的 Context 上下文中
            Context context = new Context();
            context.setVariable("title", message.getTitle());
            context.setVariable("greeting", message.getGreeting());
            context.setVariable("intro", message.getIntro());
            context.setVariable("parentAuthor", message.getParentAuthor());
            context.setVariable("parentContent", message.getParentContent());
            context.setVariable("activeAuthor", message.getActiveAuthor());
            context.setVariable("activeContent", message.getActiveContent());
            context.setVariable("articleUrl", message.getArticleUrl());

            // 3. 渲染指定的 comment_notice.html 模板文件
            String htmlContent = templateEngine.process("comment_notice", context);

            // 4. 将渲染后的 HTML 字符串装填进邮件并发送
            helper.setText(htmlContent, true); // 第二个参数 true 代表发送的是 HTML 格式邮件
            
            mailSender.send(mimeMessage);
            System.out.println("📬 [MQ评论邮件] 成功使用 HTML 模板投递至：" + message.getToEmail());

        } catch (Exception e) {
            System.err.println("❌ 评论邮件 HTML 模板渲染或发送失败：" + e.getMessage());
            // 抛出异常触发 MQ 重试机制
            throw new RuntimeException(e);
        }
    }
}
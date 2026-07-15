package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.system.entity.FriendLink;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.LINK_APPLY_QUEUE,concurrency = "1")
public class LinkNotifyConsumer {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    // 🎯 核心注入：Thymeleaf 模板引擎
    @Autowired
    private TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String fromEmail;


    @RabbitHandler
    public void handleLinkApplyNotification(FriendLink friendLink) {
        log.info("📡 捕获到一条友链申请事件，准备构建邮件矩阵: {}", friendLink.getLinkName());
        
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            
            helper.setFrom(fromEmail,"Fiee's Blog");
            helper.setTo("260043270@qq.com");
            helper.setSubject("提醒：收到新的友链加入申请！");
            
            // 🎯 核心改变：利用 Context 为 HTML 模板绑定动态变量
            Context context = new Context();
            context.setVariable("linkName", friendLink.getLinkName());
            context.setVariable("linkUrl", friendLink.getLinkUrl());
            context.setVariable("linkIntro", friendLink.getLinkIntro());
            
            // 🎯 渲染 HTML：指定 templates 目录下的文件名（不需要加 .html 后缀）
            String htmlContent = templateEngine.process("link_apply_template", context);
            
            helper.setText(htmlContent, true);
            mailSender.send(message);

        } catch (Exception e) {
            log.error("❌ 邮件异步投递失败: {}", e.getMessage());
        }
    }
}
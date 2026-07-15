package com.fiee.blog.consumer;

import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.utils.RedisUtils;
import jakarta.mail.internet.MimeMessage;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Map;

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
     * @param messagePayload 由 RabbitMQ 传输过来的包含 email 和 code 的 JSON 映射载波
     */
    @RabbitListener(queues = RabbitMqConfig.MAIL_CODE_QUEUE,concurrency = "1")
    public void consumeMailCodeMessage(Map<String, String> messagePayload) {
        if (messagePayload == null || !messagePayload.containsKey("email") || !messagePayload.containsKey("code")) {
            System.err.println("🚨 [信道警告] 抓取到无效的空载波，拒绝执行发信。");
            return;
        }

        String email = messagePayload.get("email");
        String code = messagePayload.get("code");

        try {
            // 1. 升档至高级高级 MimeMessage HTML 传输媒介
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            // ⚠️ 请确保此处的发件箱与你 application.yml 配置文件中声明的 spring.mail.username 像素级对齐
            helper.setFrom(fromEmail,"Fiee's Blog");
            helper.setTo(email);
            helper.setSubject("【Fiee's Blog】安全验证码凭证");

            // 2. 🎛️ 动态水合渲染：调取 Thymeleaf 模板引擎，定位 src/main/resources/templates/mail_template.html
            Context context = new Context();
            context.setVariable("code", code); // 🎯 将 6 位数随机验证码精准轰击打入 [[${code}]] 槽位中

            // 将 HTML 模版一键编译为全量 Inline 样式字符串
            String htmlContent = templateEngine.process("mail_template", context);

            // 3. 强行声明激活 HTML 渲染流 (第二个参数传入 true)
            helper.setText(htmlContent, true);

            // 4. 正式开火发射无线电波
            mailSender.send(mimeMessage);


        } catch (Exception mailErr) {
            System.err.println("🚨 [消费者熔断] 异步 HTML 邮件发信击穿中断，原因: " + mailErr.getMessage());
        }
    }
}
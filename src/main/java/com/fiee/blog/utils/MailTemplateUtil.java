package com.fiee.blog.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

@Slf4j
public class MailTemplateUtil {

    private static String templateContent = null;

    /**
     * 🎯 读取 resources/templates/link-notice.html 并动态替换渲染
     */
    public static String buildLinkApproveHtml(String linkName, Integer status, String reason) {
        // 1. 单例缓存：第一次读取时加载到内存中，后续直接复用，防止频繁读取磁盘造成 I/O 压力
        if (templateContent == null) {
            try {
                ClassPathResource resource = new ClassPathResource("templates/link-notice.html");
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                    templateContent = reader.lines().collect(Collectors.joining("\n"));
                }
            } catch (Exception e) {
                log.error("❌ 无法读取邮件 HTML 模板文件！", e);
                return "友情链接审批通知：您的申请已处理。"; // 兜底明文
            }
        }

        // 2. 根据状态拟定数据
        boolean isPass = (status == 1);
        String themeColor = isPass ? "#10b981" : "#ef4444";
        String statusText = isPass ? "审批通过 Notice" : "审批未通过 Notice";
        String statusIcon = isPass ? "✓" : "✗";
        String statusDesc = isPass ? "已通过 (Active)" : "未通过 (Rejected)";
        String tips = isPass ? "您的站点已成功在本站友情链接页面上架展示。期待未来更多的技术交流与互访！" 
                             : "您可以检查贵站的友情链接配置，确保已将本站正确添加后，重新提交申请。期待您的再度加入。";

        // 3. 🎯 核心：一行代码强力替换全部动态占位符
        return templateContent
                .replace("${themeColor}", themeColor)
                .replace("${statusIcon}", statusIcon)
                .replace("${statusText}", statusText)
                .replace("${linkName}", linkName)
                .replace("${statusDesc}", statusDesc)
                .replace("${reason}", reason)
                .replace("${tips}", tips);
    }
}
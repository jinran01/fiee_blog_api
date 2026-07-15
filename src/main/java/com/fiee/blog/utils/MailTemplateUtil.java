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

        String themeColor;
        String statusText;
        String statusIcon;
        String statusDesc;
        String tips;
        if (status == 1) {
            themeColor = "#10b981"; // 翡翠绿
            statusIcon = "🎉";
            statusText = "申请审核通过";
            statusDesc = "已通过审批";
            tips = "您的站点已成功在本站友情链接页面上架展示。期待未来更多的技术交流与互访！";
        } else if (status == 2) {
            themeColor = "#ef4444"; // 珊瑚红
            statusIcon = "❌";
            statusText = "申请暂未通过";
            statusDesc = "未通过审批";
            tips = "抱歉，由于您的网站暂时无法访问、内容不符或未在贵站先添加本站链接，申请暂被拒绝。欢迎调整后重新提交。";
        } else {
            themeColor = "#3b82f6"; // 科技蓝
            statusIcon = "⚙️";
            statusText = "友链信息变更";
            statusDesc = "已同步修改";
            tips = "提示：管理员已同步优化了您在本站的友链展示信息，请知悉。如有疑问请及时联系我们。";
        }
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
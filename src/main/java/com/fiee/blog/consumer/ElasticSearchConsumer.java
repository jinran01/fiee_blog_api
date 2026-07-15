package com.fiee.blog.consumer;

import com.fiee.blog.common.es.ArticleDocument;
import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.article.model.dto.ArticleSyncSearchDTO;
import com.fiee.blog.modules.system.service.EsDownloadForOssService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;


@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.ARTICLE_SEARCH_QUEUE,concurrency = "1")
public class ElasticSearchConsumer {

    @Autowired
    private ElasticsearchOperations elasticsearchOperations;

    @Autowired
    private EsDownloadForOssService ossStorageService;

    @RabbitHandler
    public void receiveMessage(ArticleSyncSearchDTO msg) {
        // 1. 🛡️ 严格健壮性检查：防御性编程，防止脏消息拖垮队列
        if (msg == null || msg.getId() == null || msg.getOssPath() == null) {
            log.error("⚠️ [ES同步消费者] 拒绝执行：收到了一条空消息或关键字段(id/ossPath)缺失的脏数据！");
            return;
        }


        try {
            // 2. 🌐 联网异步读取 OSS/七牛云 上的 Markdown 源文件
            String rawMarkdown = new String(ossStorageService.downloadTextFile(msg.getOssPath()),StandardCharsets.UTF_8);
            // 3. 🧹 核心：数据清洗与组装
            ArticleDocument doc = buildCleanedDocument(msg, rawMarkdown);
            // 4. 💾 使用标准的明文 HTTP 通道直接保存/覆盖到 ES
            elasticsearchOperations.save(doc);

        } catch (Exception e) {
            // 🛡️ 捕获所有异常，打印清晰日志，防止未捕获异常导致 MQ 死循环无限重试
            log.error("❌ [ES同步消费者] 处理文章异步同步时发生严重崩溃，目标文章ID: " + msg.getId(), e);
        }
    }

    /**
     * 针对高级检索优化的数据清洗与组装方法
     */
    private ArticleDocument buildCleanedDocument(ArticleSyncSearchDTO msg, String rawMarkdown) {
        ArticleDocument doc = new ArticleDocument();
        doc.setId(msg.getId());
        doc.setTitle(msg.getTitle());
        doc.setSummary(msg.getSummary());
        doc.setAuthorName(msg.getAuthorName());
        doc.setStatus(1); // 既然能投递到这里，必然是正式发布的可见文章

        if (rawMarkdown == null || rawMarkdown.trim().isEmpty()) {
            doc.setContent("");
            return doc;
        }

        // 🎯 Markdown 语法深度深度清洗
        // 如果把 `![](xxx.png)` 这种标签直接塞进 ES，用户搜“png”或“图片”时会搜出这篇博客，这不符合搜索体验
        String pureText = rawMarkdown
                .replaceAll("!\\[.*?\\]\\(.*?\\)", " ")      // 剔除 Markdown 图片标签 ![]()
                .replaceAll("\\[.*?\\]\\(.*?\\)", " ")       // 剔除 Markdown 超链接标签 []()
                .replaceAll("[#*`\\->\\[\\]()\\n\\r]", " ") // 剔除标题符#、粗体*、代码块`、列表-、换行符等
                .replaceAll("\\s+", " ")                     // 将连环空格合并为一个空格
                .trim();

        doc.setContent(pureText);
        return doc;
    }
}
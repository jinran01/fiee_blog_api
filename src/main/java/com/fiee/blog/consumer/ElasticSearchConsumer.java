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

/**
 * Elasticsearch 文章搜索索引异步同步消费者
 */
@Slf4j
@Component
@RabbitListener(queues = RabbitMqConfig.ARTICLE_SEARCH_QUEUE, concurrency = "1")
public class ElasticSearchConsumer {

    @Autowired
    private ElasticsearchOperations elasticsearchOperations;

    @Autowired
    private EsDownloadForOssService ossStorageService;

    @RabbitHandler
    public void receiveMessage(ArticleSyncSearchDTO msg) {
        // 1. 不可重试的脏数据防御：字段缺失直接丢弃并告警，避免无意义重试污染死信队列
        if (msg == null || msg.getId() == null || msg.getOssPath() == null) {
            log.error("⚠️ [ES同步消费者] 拒绝执行：收到空消息或关键字段(id/ossPath)缺失的脏数据！");
            return;
        }

        try {
            // 2. 联网异步读取 OSS/七牛云 上的 Markdown 源文件
            String rawMarkdown = new String(ossStorageService.downloadTextFile(msg.getOssPath()), StandardCharsets.UTF_8);
            // 3. 数据清洗与组装
            ArticleDocument doc = buildCleanedDocument(msg, rawMarkdown);
            // 4. 保存/覆盖到 ES
            elasticsearchOperations.save(doc);
        } catch (Exception e) {
            // 抛出异常交由 Spring AMQP 退避重试（3次），若全部失败则自动路由至死信队列 blog.dlq.queue
            log.error("❌ [ES同步消费者] 同步文章索引失败，将触发 MQ 重试，文章ID: {}", msg.getId(), e);
            throw new RuntimeException("ES文章索引同步失败, articleId=" + msg.getId(), e);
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

        // Markdown 语法清洗，避免图片/链接语法干扰全文检索体验
        String pureText = rawMarkdown
                .replaceAll("!\\[.*?\\]\\(.*?\\)", " ")      // 剔除 Markdown 图片标签 ![]()
                .replaceAll("\\[.*?\\]\\(.*?\\)", " ")       // 剔除 Markdown 超链接标签 []()
                .replaceAll("[#*`\\->\\[\\]()\\n\\r]", " ")  // 剔除标题符#、粗体*、代码块`、列表-、换行符等
                .replaceAll("\\s+", " ")                     // 将连续空白合并为一个空格
                .trim();

        doc.setContent(pureText);
        return doc;
    }
}

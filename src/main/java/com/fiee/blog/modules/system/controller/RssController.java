package com.fiee.blog.modules.system.controller;


import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.article.model.dto.RssArticleDTO;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.utils.RedisUtils;
import com.rometools.rome.feed.rss.Channel;
import com.rometools.rome.feed.rss.Description;
import com.rometools.rome.feed.rss.Item;
import com.rometools.rome.io.WireFeedOutput;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.fiee.blog.common.constant.CommonConstants.Redis.RSS_CACHE_KEY;

@RestController
public class RssController {
    @Autowired
    private RedisUtils redisUtils;
    @Autowired
    private ArticleMapper articleMapper;

    @GetMapping(value = "/feed", produces = "application/rss+xml;charset=UTF-8")
    public String rssFeed() {
        // 1. 🎯 优先从 Redis 缓存中抓取生成的 XML 文本
        String cachedXml = redisUtils.get(RSS_CACHE_KEY);
        if (cachedXml != null) {
            return cachedXml; // 🚀 缓存命中，直接以 0.01 秒极速吐给阅读器
        }

        // 2. 🔍 缓存未命中，开始查库构建 Channel
        Channel channel = new Channel("rss_2.0");
        channel.setTitle("Fiee's Blog");
        channel.setLink("https://www.aifiee.cn");
        channel.setDescription("关于前后台开发的个人博客");
        channel.setLanguage("zh-cn");
        channel.setPubDate(new Date());

        List<RssArticleDTO> articles = articleMapper.selectLatestRssArticles(5);
        List<Item> items = new ArrayList<>();

        for (RssArticleDTO article : articles) {
            Item item = new Item();
            item.setTitle(article.getTitle());
            item.setLink("https://www.aifiee.cn/article/" + article.getId());
            item.setAuthor(article.getUsername() != null ? article.getUsername() : "Fiee");

            Description desc = new Description();
            desc.setType("text/plain");
            desc.setValue(article.getSummary() != null ? article.getSummary() : "点击标题阅读全文...");
            item.setDescription(desc);

            item.setPubDate(article.getCreateTime() != null ? java.sql.Timestamp.valueOf(article.getCreateTime()) : new Date());
            items.add(item);
        }
        channel.setItems(items);

        // 3. 🎯 核心：利用 ROME 工具将对象输出为标准 XML 字符串
        String xmlContent = "";
        try {
            WireFeedOutput output = new WireFeedOutput();
            xmlContent = output.outputString(channel);

            // 4. 🎯 写入 Redis 缓存，设置 1 小时自动过期
            redisUtils.set(RSS_CACHE_KEY, xmlContent, 1, TimeUnit.HOURS);

        } catch (Exception e) {
            // 如果转换失败，降级返回一个基础的空或报错提示，不影响主流程
            xmlContent = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\"><channel><title>Render Error</title></channel></rss>";
        }

        return xmlContent;
    }
}
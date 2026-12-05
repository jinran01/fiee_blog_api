package com.fiee.blog.modules.article.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.es.ArticleDocument;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 前台门户：文章只读控制器
 * 🔓 公开接口豁免 Sa-Token 鉴权，面向全网公开
 */
@Slf4j
@RestController
@RequestMapping("/api/v1")
public class PortalArticleController {

    @Resource
    private ArticleService articleService;

    @Operation(summary = "前台分页检索已发布文章", description = "强制在拦截层过滤掉状态为 0 的草稿文章，确保安全性")
    @GetMapping("/public/article/page")
    public Result<IPage<ArticleListVO>> getPublishedArticlePage(
            @Parameter(description = "分页检索条件(支持标题、分类过滤)") ArticleQueryParam queryParam) {
        queryParam.setStatus(CommonConstants.Status.ARTICLE_PUBLISHED);
        // 强制锁死仅查询未删除文章，防止前台通过 isDeleted=1 窥探回收站
        queryParam.setIsDeleted(0);
        return Result.success(articleService.getArticlePage(queryParam));
    }

    @Operation(summary = "前台获取文章详情", description = "先校验文章已发布再自增阅读量，防止草稿探测刷高计数")
    @GetMapping("/public/article/detail/{id}")
    public Result<ArticleDetailVO> getArticleDetail(
            @Parameter(description = "文章ID", required = true) @PathVariable("id") Long id) {
        // publishedOnly = true（先拦截草稿，防刷阅读量）, incrementViews = true
        ArticleDetailVO detail = articleService.getArticleDetail(id, true, true);
        return Result.success(detail);
    }

    /**
     * 👍 点赞 / 取消点赞 (强校验登录)
     */
    @Operation(summary = "文章点赞")
    @AccessLimit(seconds = 3, maxCount = 1)
    @PostMapping("/article/like/{id}")
    public Result<Map<String, Object>> toggleLike(@PathVariable("id") Long id) {
        Map<String, Object> metrics = articleService.toggleLike(id);
        return Result.success(metrics);
    }

    /**
     * ⭐ 收藏 / 取消收藏 (强校验登录)
     */
    @Operation(summary = "文章收藏")
    @AccessLimit(seconds = 3, maxCount = 1)
    @PostMapping("/article/star/{id}")
    public Result<Map<String, Object>> toggleStar(@PathVariable("id") Long id) {
        Map<String, Object> metrics = articleService.toggleStar(id);
        return Result.success(metrics);
    }

    @GetMapping("/public/search/article")
    public Result<List<ArticleDocument>> searchArticles(@RequestParam(value = "keyword", required = false) String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return Result.success(Collections.emptyList());
        }
        try {
            return Result.success(articleService.searchArticles(keyword.trim()));
        } catch (Exception e) {
            // 记录完整异常日志后再降级返回空列表，便于运维排查 ES 故障
            log.error("❌ [前台搜索] Elasticsearch 检索异常，keyword: [{}]", keyword, e);
            return Result.success(Collections.emptyList());
        }
    }
}

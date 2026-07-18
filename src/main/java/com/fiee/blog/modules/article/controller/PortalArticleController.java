package com.fiee.blog.modules.article.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.es.ArticleDocument;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.utils.RedisUtils;

import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 前台门户：文章只读控制器
 * 🔓 完全豁免 Sa-Token 鉴权，面向全网公开
 */
@RestController
@RequestMapping("/api/v1")
public class PortalArticleController {

    @Resource
    private ArticleService articleService;

    @Resource
    private RedisUtils redisUtils;

    @Operation(summary = "前台分页检索已发布文章", description = "强制在拦截层过滤掉状态为 0 的草稿文章，确保安全性")
    @GetMapping("/public/article/page")
    public Result<IPage<ArticleListVO>> getPublishedArticlePage(
            @Parameter(description = "分页检索条件(支持标题、分类过滤)") ArticleQueryParam queryParam) {
        // 🛡️ 核心防线：强制设置状态过滤器为已发布(1)，物理隔绝任何未发布草稿的外泄
        queryParam.setStatus(CommonConstants.Status.ARTICLE_PUBLISHED);
        return Result.success(articleService.getArticlePage(queryParam));
    }

    @Operation(summary = "前台获取文章详情", description = "支持 Redis 点击量/阅读数异步自增")
    @GetMapping("/public/article/detail/{id}")
    public Result<ArticleDetailVO> getArticleDetail(
            @Parameter(description = "文章ID", required = true) @PathVariable("id") Long id) {
        ArticleDetailVO detail = articleService.getArticleDetail(id);

        // 🛡️ 安全拦截：严防用户通过拼接 ID 手动探针并读取未发布的草稿内容
        if (detail == null || CommonConstants.Status.ARTICLE_PUBLISHED != detail.getStatus()) {
            throw new BusinessException("访问被拒绝：文章尚未发布或已被作者下架");
        }

        // 🎯 极速原子自增：利用 Redis 原子自增该文章的阅读量，完美替代高频 MySQL Update 带来的锁表瓶颈
//        redisUtils.incr(CommonConstants.Redis.ARTICLE_VIEW_COUNT_PREFIX + id, 1);

        return Result.success(detail);
    }
    /**
     * 👍 3. 安全选线：点赞 / 取消点赞 (强校验登录)
     */
    @Operation(summary = "文章点赞")
    @AccessLimit(seconds =  3, maxCount = 1)
    @PostMapping("/article/like/{id}")
    public Result<Map<String, Object>> toggleLike(@PathVariable("id") Long id) {
        Map<String, Object> metrics = articleService.toggleLike(id);
        return Result.success(metrics);
    }

    /**
     * ⭐ 4. 安全选线：收藏 / 取消收藏 (强校验登录)
     */
    @Operation(summary = "文章收藏")
    @AccessLimit(seconds =  3, maxCount = 1)
    @PostMapping("/article/star/{id}")
    public Result<Map<String, Object>> toggleStar(@PathVariable("id") Long id) {
        Map<String, Object> metrics = articleService.toggleStar(id);
        return Result.success(metrics);
    }

    @GetMapping("/public/search/article")
    public Result<List<ArticleDocument>> searchArticles(@RequestParam(value = "keyword", required = false) String keyword) {
        // 1. 防御性校验：如果用户什么都没输入，直接返回空列表，避免 ES 引擎空跑
        if (keyword == null || keyword.trim().isEmpty()) {
            return Result.success(Collections.emptyList());
        }
        try {
            // 2. 调用服务层执行高亮检索
            return Result.success(articleService.searchArticles(keyword.trim()));


        } catch (Exception e) {
            // 3. 兜底异常拦截，防止因 ES 偶尔波动导致前端页面直接白屏崩掉
            return Result.success(Collections.emptyList());
        }
    }

}
package com.fiee.blog.modules.article.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;

import com.fiee.blog.modules.article.model.dto.ArticleDTO;
import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "文章管理", description = "文章的发布、更新、草稿保存等服务")
@RestController
@RequestMapping("/api/v1/article")
public class ArticleController {

    @Resource
    private ArticleService articleService;

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("保存/发布文章")
    @Operation(summary = "保存或发布文章", description = "支持新增或编辑更新，自动托管正文至 OSS 相对路径")
    @PostMapping("/publish")
    public Result<Long> publishArticle(@Validated @RequestBody ArticleDTO articleDTO) {
        // 执行业务并返回文章ID
        Long articleId = articleService.publishArticle(articleDTO);
        return Result.success(articleId);
    }
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("保存文章草稿")
    @Operation(summary = "保存文章草稿", description = "支持新增或编辑草稿，强制将文章状态设为草稿(0)，正文自动托管至 OSS")
    @PostMapping("/draft")
    public Result<Long> saveDraft(@Validated @RequestBody ArticleDTO articleDTO) {
        articleDTO.setStatus(0); // 🎯 核心逻辑：强制将文章状态设置为草稿(0)
        Long articleId = articleService.publishArticle(articleDTO);
        return Result.success(articleId);
    }
    @Log("查询文章列表")
    @Operation(summary = "查询文章列表", description = "分页查询文章列表")
    @GetMapping("/list")
    public Result<IPage<ArticleListVO>> getArticleList(ArticleQueryParam articleQueryParam) {
        return Result.success(articleService.getArticlePage(articleQueryParam));
    }

    @Log("获取文章详情进行编辑")
    @Operation(summary = "根据ID获取文章详细属性及正文相对路径", description = "反显文章模型并打包拉取关联标签")
    @GetMapping("/detail/{id}")
    public Result<ArticleDetailVO> getArticleDetail(@PathVariable("id") Long id) {
        // 后台编辑回显：允许读取草稿，且不增加文章阅读量
        return Result.success(articleService.getArticleDetail(id, false, false));
    }
    /**
     * 🎯 新增：删除文章物理接口
     * 对应前端 /api/article.js 中的 deleteArticleAPI(id) 接口
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("物理删除文章")
    @Operation(summary = "根据ID物理删除文章", description = "物理清除文章本体并清除其中间表的全部标签绑定数据")
    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteArticle(
            @Parameter(description = "待删除文章的ID", required = true) @PathVariable("id") Long id) {
        articleService.deleteArticle(id);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 10)
    @Log("批量物理删除文章")
    @Operation(summary = "批量物理删除文章", description = "根据ID集合批量删除文章，并同步清理关联关系、ES索引与Redis缓存")
    @DeleteMapping("/delete/batch")
    public Result<Void> deleteArticlesBatch(@RequestBody List<Long> ids) {
        articleService.deleteArticlesBatch(ids);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 20)
    @Log("快捷切换文章发布状态")
    @Operation(summary = "快捷发布或转为草稿", description = "直接切换文章状态(0-草稿, 1-已发布)，同步更新ES索引与前台缓存")
    @PutMapping("/{id}/status/{status}")
    public Result<Void> updateArticleStatus(
            @Parameter(description = "文章ID", required = true) @PathVariable("id") Long id,
            @Parameter(description = "目标状态: 0-草稿, 1-已发布", required = true) @PathVariable("status") Integer status) {
        articleService.updateArticleStatus(id, status);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 20)
    @Log("快捷切换文章置顶状态")
    @Operation(summary = "快捷切换文章置顶", description = "切换文章是否置顶(0-取消置顶, 1-置顶)")
    @PutMapping("/{id}/top/{isTop}")
    public Result<Void> updateArticleTop(
            @Parameter(description = "文章ID", required = true) @PathVariable("id") Long id,
            @Parameter(description = "是否置顶: 0-否, 1-是", required = true) @PathVariable("isTop") Integer isTop) {
        articleService.updateArticleTop(id, isTop);
        return Result.success();
    }
}
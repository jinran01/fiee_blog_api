package com.fiee.blog.modules.article.controller;


import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.entity.Comment;
import com.fiee.blog.modules.article.model.dto.CommentAuditDTO;
import com.fiee.blog.modules.article.model.dto.CommentSaveDTO;
import com.fiee.blog.modules.article.model.vo.CommentVO;
import com.fiee.blog.modules.article.param.CommentPageQueryParam;
import com.fiee.blog.modules.article.param.CommentQueryParam;
import com.fiee.blog.modules.article.param.ReplyPageQueryParam;
import com.fiee.blog.modules.article.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BlogCommentController {
    @Autowired
    private CommentService commentService;

    /**
     * 👁️ 端点 A [公开]：【主评论】流式分页拉取 (瀑布流底座)
     * 仅返回 parent_id = 0 的主评论，不夹带 replies 数组，极致瘦身
     */
    @Operation(summary = "查询文章主评论", description = "分页查询文主评论")
    @GetMapping("/public/comment/root-page")
    public Result<IPage<CommentVO>> getRootCommentPage(CommentPageQueryParam queryParam) {
        return Result.success(commentService.obtainRootCommentPage(queryParam));
    }

    /**
     * 👁️ 端点 B [公开]：【独立回复流】局部翻页拉取
     * 点击指定主评论下方的页码时，局部精准查出该主评论名下的子代回复
     */
    @Operation(summary = "查询文章主评论回复", description = "分页查询文主评论回复")
    @GetMapping("/public/comment/reply-page")
    public Result<IPage<CommentVO>> getReplyPage(ReplyPageQueryParam queryParam) {
        return Result.success(commentService.obtainReplyPage(queryParam));
    }

    /**
     * 🚀 2. [强鉴权端点] 部署发射新评论 / 新回复 (一、二级合并通用接口)
     * 强强咬合前台身份令牌，防止越权伪造昵称
     */
    @Log(value = "发送评论")
    @Operation(summary = "发送评论", description = "发送评论")
    @AccessLimit(seconds =  60, maxCount = 3)
    @PostMapping("/auth/comment/launch")
    public Result<Boolean> launchComment(@RequestBody CommentSaveDTO saveDTO) {
        boolean success = commentService.saveCommentOrReply(saveDTO);
        return success ? Result.success(true) : Result.fail("数据包中枢拒绝写入");
    }



    /**
     * 🎯 对应前端 getCommentPageAPI
     * 后台分页/条件查询文章评论列表
     */
    @Operation(summary = "后台获取评论列表", description = "后台获取评论列表")
    @GetMapping("/comment/page")
    public Result<IPage<Comment>> getCommentPage(CommentQueryParam queryParam) {
        IPage<Comment> pageResult = commentService.getCommentPage(queryParam);
        return Result.success(pageResult);
    }

    /**
     * 🎯 对应前端 auditCommentAPI
     * 管理员审核评论状态
     */
    @AccessLimit(seconds = 60, maxCount = 10)
    @Log(value = "后台审核评论")
    @Operation(summary = "后台审核评论", description = "后台审核评论")
    @PutMapping("/comment/audit")
    public Result<Boolean> auditComment(@Validated @RequestBody CommentAuditDTO auditDTO) {
        boolean success = commentService.auditComment(auditDTO);
        return Result.success(success);
    }

    /**
     * 🎯 对应前端 deleteCommentAPI
     * 根据 ID 物理或级联删除评论项
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log(value = "后台删除评论")
    @Operation(summary = "后台删除评论", description = "后台删除评论")
    @DeleteMapping("/comment/delete/{id}")
    public Result<Boolean> deleteComment(@PathVariable Long id) {
        boolean success = commentService.deleteCommentWithChildren(id);
        return Result.success(success);
    }

    /**
     * 后台批量删除评论（级联清理子回复，与留言批量删除风格一致）
     */
    @AccessLimit(seconds = 60, maxCount = 10)
    @Log(value = "后台批量删除评论")
    @Operation(summary = "后台批量删除评论", description = "批量删除评论并级联清除其下属子回复，单次最多100条")
    @DeleteMapping("/comment/delete")
    public Result<Boolean> deleteCommentsBatch(@RequestBody List<Long> ids) {
        boolean success = commentService.deleteCommentsBatch(ids);
        return Result.success(success);
    }
}
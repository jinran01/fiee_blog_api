package com.fiee.blog.modules.article.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CommentSaveDTO {
    @NotNull(message = "参数异常：目标文章线槽缺失")
    private Long articleId;

    @NotBlank(message = "载波验证失败：回复正文内容不得留空")
    private String content;

    // 💡 级联关键点：顶级主评论传 0 或不传；回复别人时，传所属的一级主评论 ID
    private Long parentId;

    // 可选：当前你正在点击的那个具体评论/回复的 ID (用于后端脱水出被回复人的昵称)
    private Long replyCommentId;
}
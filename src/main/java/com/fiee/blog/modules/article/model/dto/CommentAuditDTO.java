package com.fiee.blog.modules.article.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CommentAuditDTO {
    @NotNull(message = "评论ID不能为空")
    private Long id;

    @NotNull(message = "审核状态不能为空")
    private Integer status; // 1-通过 2-未通过
}
package com.fiee.blog.modules.article.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class CommentAuditDTO {
    /**
     * 单条审核时的评论 ID（兼容旧接口调用）
     */
    private Long id;

    /**
     * 批量审核时的评论 ID 集合
     */
    private List<Long> ids;

    @NotNull(message = "审核状态不能为空")
    private Integer status; // 1-通过 2-未通过
}
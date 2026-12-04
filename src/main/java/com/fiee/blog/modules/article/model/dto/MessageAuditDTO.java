package com.fiee.blog.modules.article.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 留言审核 DTO（兼容单条 id 与批量 ids）
 */
@Data
public class MessageAuditDTO {
    /**
     * 单条审核时的留言 ID（兼容旧接口调用）
     */
    private Long id;

    /**
     * 批量审核时的留言 ID 集合
     */
    private List<Long> ids;

    /**
     * 目标状态：0-显示(通过)，1-隐藏(拒绝)
     */
    @NotNull(message = "审核状态不能为空")
    private Integer status;
}

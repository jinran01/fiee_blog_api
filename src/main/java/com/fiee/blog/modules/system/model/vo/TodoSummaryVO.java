package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 后台顶部待办小铃铛聚合统计 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "后台待办审核事项聚合统计")
public class TodoSummaryVO {

    @Schema(description = "待处理审核总条数（pendingComments + pendingLinks，用于小铃铛红点角标）")
    private long total;

    @Schema(description = "待审核评论数（status = 0）")
    private long pendingComments;

    @Schema(description = "待审核友链申请数（status = 0）")
    private long pendingLinks;

    @Schema(description = "草稿箱文章数（status = 0 且未删除，仅作参考展示，不计入审核红点 total）")
    private long draftArticles;

    @Schema(description = "已隐藏留言数（status = 1，仅作参考展示，不计入审核红点 total）")
    private long hiddenMessages;
}

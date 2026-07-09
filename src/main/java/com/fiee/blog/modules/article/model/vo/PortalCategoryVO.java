package com.fiee.blog.modules.article.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 前台门户专用分类 VO 对象
 * 携带当前分类下已发布博文的精确汇总统计数
 */
@Data
@Schema(description = "前台门户专用分类及博文数统计模型")
public class PortalCategoryVO {

    @Schema(description = "分类ID")
    private Long id;

    @Schema(description = "分类名称")
    private String categoryName;

    @Schema(description = "当前分类下已发布的博文数量")
    private Long count;
}
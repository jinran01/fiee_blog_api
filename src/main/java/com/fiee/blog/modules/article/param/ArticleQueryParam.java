package com.fiee.blog.modules.article.param;


import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文章多条件分页查询参数对象
 * 继承自统一的分页基础参数类 BasePageParam
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "文章分页查询条件参数")
public class ArticleQueryParam extends BasePageParam {

    @Schema(description = "文章标题 (支持模糊匹配)")
    private String title;

    @Schema(description = "文章分类ID")
    private Long categoryId;

    @Schema(description = "文章发布状态 (0:草稿, 1:已发布)")
    private Integer status;

    @Schema(description = "Article tag name")
    private String tagName;

    @Schema(description = "回收站筛选 (0-正常文章, 1-回收站文章，默认 0)")
    private Integer isDeleted = 0;
}

package com.fiee.blog.modules.article.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章列表数据展示对象 (VO)
 */
@Data
@Schema(description = "文章列表分页展示响应对象")
public class ArticleListVO {

    @Schema(description = "文章ID")
    private Long id;

    @Schema(description = "文章标题")
    private String title;

    @Schema(description = "文章正文 (.md 相对路径)")
    private String content;

    @Schema(description = "分类ID")
    private Long categoryId;

    @Schema(description = "分类名称")
    private String categoryName;

    @Schema(description = "文章封面图 (相对路径)")
    private String coverUrl;

    @Schema(description = "内容摘要")
    private String summary;

    @Schema(description = "文章标签名称集合")
    private List<String> tags;

    @Schema(description = "文章状态 (0:草稿, 1:已发布)")
    private Integer status;

    @Schema(description = "是否置顶(0:否, 1:是)")
    private Integer istop;

    @Schema(description = "创建者用户ID")
    private Long creator;

    @Schema(description = "作者昵称")
    private String authorName;

    @Schema(description = "浏览量")
    private String views;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}

package com.fiee.blog.modules.article.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 接收前端发布/更新文章的 DTO 传输对象
 */
@Data
@Schema(description = "发布/更新文章提交表单对象")
public class ArticleDTO {

    @Schema(description = "文章ID (更新时必填，新增时留空)")
    private Long id;

    @Schema(description = "文章标题", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;

    @Schema(description = "文章正文 (💥此处存放的是前端上传至 OSS 成功后返回的相对路径，如: blog/upload/texts/xxx.md)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String content;

    @Schema(description = "文章分类ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long categoryId;

    @Schema(description = "文章封面图绝对路径 (OSS URL)")
    private String coverUrl;

    @Schema(description = "内容摘要")
    private String summary;

    @Schema(description = "文章状态 (0:草稿, 1:已发布)")
    private Integer status;

    @Schema(description = "是否置顶(0:否, 1:是)")
    private Integer istop;

    @Schema(description = "文章标签名称集合 (例如: ['Vue3', 'OSS', 'Spring'])")
    private List<String> tags;
}

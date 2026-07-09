package com.fiee.blog.modules.article.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 文章分类 VO 展示层对象
 * 与前端 publish.vue 以及 getCategoryListAPI() 绑定的结构完美一致
 */
@Data
@Schema(description = "文章分类响应数据对象")
public class CategoryVO {

    @Schema(description = "分类ID")
    private Long id;

    @Schema(description = "分类名称")
    private String categoryName;
}
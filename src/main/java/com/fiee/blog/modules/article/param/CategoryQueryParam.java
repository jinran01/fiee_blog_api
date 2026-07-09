package com.fiee.blog.modules.article.param;


import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分类多条件分页查询参数对象
 * 继承自统一的分页基础参数类 BasePageParam
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "分类分页条件查询参数")
public class CategoryQueryParam extends BasePageParam {

    @Schema(description = "分类名称 (支持模糊匹配)")
    private String CategoryName;
}
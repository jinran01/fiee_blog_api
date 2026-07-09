package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 标签多条件分页查询参数对象
 * 继承自统一的分页基础参数类 BasePageParam
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "标签分页查询参数")
public class TagQueryParam extends BasePageParam {

    @Schema(description = "标签名称 (支持模糊匹配)")
    private String tagName;
}
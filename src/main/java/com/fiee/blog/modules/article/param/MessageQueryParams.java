package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "分类分页条件查询参数")
public class MessageQueryParams extends BasePageParam {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    
    // 模糊检索过滤字段
    private String username;
    private String content;
}
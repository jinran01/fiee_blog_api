package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CommentPageQueryParam extends BasePageParam {
    @NotNull(message = "文章线槽序列不得为空")
    private Long articleId;
    
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
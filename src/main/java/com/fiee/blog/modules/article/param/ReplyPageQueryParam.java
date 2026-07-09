package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import lombok.Data;

@Data
public class ReplyPageQueryParam extends BasePageParam {
    private Long parentId; // 目标主评论 ID
    private Integer pageNum = 1;
    private Integer pageSize = 5; // 回复流通常紧凑，建议每页5条
}
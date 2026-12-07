package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CommentQueryParam extends BasePageParam {
    private Integer status;     // 0-待审核 1-通过 2-未通过
    private Long articleId;     // 关联的文章ID
    private String articleTitle; // 关联的文章标题（模糊搜索）
    private String nickname;    // 发表用户昵称（用于模糊搜索）
}
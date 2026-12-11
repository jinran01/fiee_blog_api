package com.fiee.blog.modules.article.model.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class CommentVO {
    private Long id;
    private String nickname; // 映射自 username.vue]
    private String avatar;
    private String time;   // 规格化除T后的字符串.vue]
    private String content;
    private Long parentId;
    private String replyNickname;

    /**
     * 该条评论是否由当前文章作者发表（由后端比对 comment.userId == article.creator 生成，不暴露 userId，100% 防伪造）
     */
    @JsonProperty("isAuthor")
    private Boolean isAuthor;

    private Integer totalRepliesCount;
    // 子代集合槽
    private List<CommentVO> replies;
}
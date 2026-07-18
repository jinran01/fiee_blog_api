package com.fiee.blog.modules.article.model.vo;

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

    private Integer totalRepliesCount;
    // 子代集合槽
    private List<CommentVO> replies;
}
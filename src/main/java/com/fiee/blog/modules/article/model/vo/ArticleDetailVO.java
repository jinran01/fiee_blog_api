package com.fiee.blog.modules.article.model.vo;

import com.fiee.blog.modules.article.model.dto.AdjacentArticleDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 文章详情展示对象 (VO)
 * 完美咬合前端 publish.vue 的数据模型反显
 */
@Data
@Schema(description = "文章编辑与展示详情响应对象")
public class ArticleDetailVO {

    @Schema(description = "文章ID")
    private Long id;

    @Schema(description = "文章标题")
    private String title;

    //作者id
    private Long creator;
    //作者用户名
//    private String username;
    //作者昵称
    private String nickname;

    @Schema(description = "文章正文 (.md 相对路径)")
    private String content;

    @Schema(description = "分类ID")
    private Long categoryId;

    //文章分类
    private String categoryName;
    //文章作者头像
    private String avatar;

    @Schema(description = "文章封面图 (相对路径)")
    private String coverUrl;

    @Schema(description = "内容摘要")
    private String summary;

    @Schema(description = "文章状态 (0:草稿, 1:已发布)")
    private Integer status;

    @Schema(description = "是否置顶(0:否, 1:是)")
    private Integer istop;

    @Schema(description = "标签名称集合")
    private List<String> tags;
    /**
     * 创建时间
     */
    private LocalDateTime createTime;
    // 📊 核心动态原子指标
    private Long views;
    private Long likes;
    private Long stars;

    // 🔐 当前登录审查状态（若未登录则全返还 false）
    private Boolean isLiked = false;
    private Boolean isStarred = false;

    Map<String, AdjacentArticleDTO> AdjacentArticle;
}

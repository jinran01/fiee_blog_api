package com.fiee.blog.modules.article.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章收藏关联表实体
 * 对应数据库表 tb_article_star，联合唯一索引 uk_user_article(user_id, article_id)
 */
@Data
@TableName("tb_article_star")
public class ArticleStar {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long articleId;

    private LocalDateTime createTime;
}

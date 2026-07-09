package com.fiee.blog.modules.article.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 文章-标签关联表
 * @TableName tb_article_tag
 */
@TableName(value ="tb_article_tag")
@Data
public class ArticleTag {
    /**
     * 文章ID
     */
    @TableId
    private Long articleId;

    /**
     * 标签ID
     */
    private Long tagId;


}
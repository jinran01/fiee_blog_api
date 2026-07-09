package com.fiee.blog.modules.article.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 文章表
 * @TableName tb_article
 */
@TableName(value ="tb_article")
@Data
public class Article {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;
    /**
     * 作者
     */
    private Long creator;
    /**
     * 文章标题
     */
    private String title;

    /**
     * 文章摘要(用于列表页展示)
     */
    private String summary;

    /**
     * 文章正文(Markdown格式)
     */
    private String content;
    /**
     * 文章浏览数据
     */
    private Long views;
    private Long likes;
    private Long stars;
    /**
     * 文章封面图URL
     */
    private String coverUrl;

    /**
     * 所属分类ID
     */
    private Long categoryId;

    /**
     * 浏览量
     */
    private Integer viewCount;

    /**
     * 状态 (0-草稿, 1-已发布)
     */
    private Integer status;

    /**
     * 是否置顶 (0-否, 1-是)
     */
    private Integer isTop;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 逻辑删除
     */
    private Integer isDeleted;

}
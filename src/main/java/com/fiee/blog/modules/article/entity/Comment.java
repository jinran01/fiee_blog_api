package com.fiee.blog.modules.article.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

/**
 * 文章评论及多级回复管理表
 * @TableName tb_comment
 */
@TableName(value ="tb_comment")
@Data
public class Comment {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 关联的文章ID
     */
    private Long articleId;

    /**
     * 关联的文章标题（非数据库列，后台分页查询时批量回填）
     */
    @TableField(exist = false)
    private String articleTitle;

    /**
     * 发表用户ID
     */
    private Long userId;

    /**
     * 用户昵称
     */
    private String nickname;

    /**
     * 头像路径或Emoji
     */
    private String avatar;

    /**
     * 评论/回复载波内容
     */
    private String content;

    /**
     * 顶级评论为0，子回复指向父级评论的ID
     */
    private Long parentId;

    /**
     * 被回复者用户ID (选填)
     */
    private Long replyUserId;

    /**
     * 被回复者昵称 (选填)
     */
    private String replyNickname;
    /**
     * 审核
     */
    private Integer status;
    /**
     * 发表时间
     */
    private Date createTime;

}
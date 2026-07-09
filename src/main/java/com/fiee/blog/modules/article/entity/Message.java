package com.fiee.blog.modules.article.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Date;
import lombok.Data;

/**
 * 全息留声留言板数据表
 * @TableName tb_message
 */
@TableName(value ="tb_message")
@Data
public class Message implements Serializable {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 发送者昵称
     */
    private String username;

    /**
     * 头像相对路径或Emoji
     */
    private String avatar;

    /**
     * 留言载波内容
     */
    private String content;

    /**
     * 0-显示，1-隐藏
     */
    private Integer status;

    /**
     * 广播发射时间
     */
    private LocalDateTime createTime;

}
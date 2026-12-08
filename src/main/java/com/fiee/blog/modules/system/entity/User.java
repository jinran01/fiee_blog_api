package com.fiee.blog.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;
import java.util.Date;
import lombok.Data;

/**
 * 系统用户表
 * @TableName tb_user
 */
@TableName(value ="tb_user")
@Data
public class User {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 用户名
     */
    private String username;

    /**
     * 密码(加密后)
     */
    private String password;

    /**
     * 是否已设置本地密码 (0-未设置, 1-已设置)
     */
    private Integer hasPassword;

    /**
     * 昵称/笔名
     */
    private String nickname;

    /**
     * 头像URL
     */
    private String avatar;

    /**
     * 邮箱
     */
    private String email;

    /**
     * 邮箱
     */
    private String phone;
    /**
     * 账号状态 (1-启用, 0-已禁用)
     */
    private Integer status;
    /**
     * 登录ip
     */
    private String loginIp;
    /**
     * 登录类型（1-普通 2-QQ 3-Github）
     */
    private Integer loginType;
    /**
     * 最后一次登录
     */
    private LocalDateTime lastLoginTime;
    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 逻辑删除标识 (0-未删除, 1-已删除)
     */
    private Integer isDeleted;
}
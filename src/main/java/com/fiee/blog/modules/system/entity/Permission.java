package com.fiee.blog.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Date;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 权限资源表
 * @TableName tb_permission
 */
@TableName(value ="tb_permission")
@Data
public class Permission implements Serializable {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long parentId;

    /**
     * 节点类型 (0-模块分组/目录, 1-真实API路径)
     */
    private Integer type;
    /**
     * 权限名称(如: 发布文章, 删除文章)
     */
    private String name;

    /**
     * 权限标识(如: article:publish, article:delete)
     */
    private String permissionCode;

    /**
     * 后端API请求路径(支持通配符，如: /api/v1/article/delete/*)
     */
    private String uri;

    /**
     * 请求方式(POST, GET, PUT, DELETE, *代表不限)
     */
    private String method;

    /**
     * 权限描述
     */
    private String description;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

}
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
 * 前端菜单路由表
 * @TableName tb_menu
 */
@TableName(value ="tb_menu")
@Data
public class Menu implements Serializable {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 父菜单ID，顶级菜单为0
     */
    private Long parentId;

    /**
     * 菜单名称(前端路由的name)
     */
    private String name;

    /**
     * 菜单标题(左侧导航栏显示的文字)
     */
    private String title;

    /**
     * 路由路径(如 /article/list)
     */
    private String path;

    /**
     * 前端组件路径(如 views/article/index)
     */
    private String component;

    /**
     * 菜单图标(Element Plus 图标名)
     */
    private String icon;

    /**
     * 排序数字，越小越靠前
     */
    private Integer sortNum;

    /**
     * 是否隐藏(0:显示 1:隐藏，比如一些详情页不需要显示在菜单栏)
     */
    private Integer isHidden;

    /**
     * 
     */
    private LocalDateTime createTime;

    /**
     * 
     */
    private LocalDateTime updateTime;

}
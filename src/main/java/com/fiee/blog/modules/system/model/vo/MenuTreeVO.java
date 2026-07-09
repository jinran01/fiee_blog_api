package com.fiee.blog.modules.system.model.vo;

import lombok.Data;
import java.util.List;

@Data
public class MenuTreeVO {
    private Long id;
    private Long parentId;
    private String name;
    private String title;
    private String path;
    private String component;
    private String icon;
    private Integer sortNum;
    private Integer isHidden;
    // 子菜单列表
    private List<MenuTreeVO> children;
}
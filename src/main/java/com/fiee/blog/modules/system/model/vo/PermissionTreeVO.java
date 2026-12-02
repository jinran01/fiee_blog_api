package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 权限树形展示对象 (VO)
 * 支持无限层级 Children 嵌套
 */
@Data
@Schema(description = "自关联多级权限树响应对象")
public class PermissionTreeVO {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "父节点ID，顶级资源为0")
    private Long parentId;

    @Schema(description = "节点类型 (0-模块分组/目录, 1-真实API路径)")
    private Integer type;

    @Schema(description = "权限名称")
    private String name;

    @Schema(description = "权限唯一代码标识")
    private String permissionCode;

    @Schema(description = "后端API路由拦截路径")
    private String uri;

    @Schema(description = "HTTP请求方式")
    private String method;

    @Schema(description = "权限功能描述")
    private String description;

    @Schema(description = "创建时间")
    private String createTime;

    @Schema(description = "后代子权限节点集合")
    private List<PermissionTreeVO> children = new ArrayList<>();
}
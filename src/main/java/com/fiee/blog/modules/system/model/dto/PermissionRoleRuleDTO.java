package com.fiee.blog.modules.system.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * RBAC 接口路由与角色映射规则 DTO（用于 Redis 缓存与 Java 侧路由匹配）
 */
@Data
public class PermissionRoleRuleDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 后端 API 路径模式（支持静态路径、{id} 占位符及 Ant 通配符）
     */
    private String uri;

    /**
     * HTTP 请求方法（GET/POST/PUT/DELETE/*）
     */
    private String method;

    /**
     * 允许访问该路由的角色编码（如 admin, author, user）
     */
    private String roleCode;
}

package com.fiee.blog.modules.system.model.dto;

/**
 * 登录请求参数
 */
public record ReqLoginDTO(
    String username,
    String password
) {}
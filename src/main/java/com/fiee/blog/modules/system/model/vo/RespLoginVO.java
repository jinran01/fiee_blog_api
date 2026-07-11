package com.fiee.blog.modules.system.model.vo;

/**
 * 登录成功返回给前端的数据体
 */
public record RespLoginVO(
    String token,         // Token 字符串
//    String tokenName,   // Token 的 Header 名称（如 Authorization）
    String username,
    String nickname,    // 用户昵称，方便前端在右上角展示
    String avatar,       // 用户头像
    String email,
    String phone
) {}
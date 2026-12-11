package com.fiee.blog.modules.system.model.vo;

import java.util.List;

/**
 * 登录成功返回给前端的数据体
 */
public record RespLoginVO(
    String token,         // Token 字符串
    String username,
    String nickname,      // 用户昵称，方便前端在右上角展示
    String avatar,        // 用户头像
    String email,
    String phone,
    Boolean isAdmin,      // 是否拥有超级管理员(admin)角色，供前台决定是否显示「控制台」入口
    List<String> roles    // 当前用户持有的角色编码列表（如 ["admin"] / ["author"] / ["user"]）
) {}

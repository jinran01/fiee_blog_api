package com.fiee.blog.modules.system.model.dto;

import lombok.Data;

/**
 * 个人资料更新资产装填 DTO
 */
@Data
public class UserUpdateDto {
    private Long id;          // 用户唯一标识
    private String username;  // 账号名（通常为只读）
    private String nickname;  // 平台显示昵称
    private String avatar;    // 头像绝对路径
    private String phone;     // 手机号凭证
    private String email;     // 电子邮箱凭证
    private String emailCode; // 6位邮箱验证码
}
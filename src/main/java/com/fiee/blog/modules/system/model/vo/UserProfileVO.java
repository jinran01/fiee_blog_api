package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 个人资料展示对象 (VO)
 * 完美匹配前端 profile/index.vue 中的 userForm 属性结构
 */
@Data
@Schema(description = "用户个人详细资料响应对象")
public class UserProfileVO {

    @Schema(description = "用户ID")
    private Long id;

    @Schema(description = "登录账号")
    private String username;

    @Schema(description = "用户昵称")
    private String nickname;

    @Schema(description = "手机号码")
    private String phone;

    @Schema(description = "电子邮箱")
    private String email;

    @Schema(description = "头像相对路径/绝对URL")
    private String avatar;

    @Schema(description = "系统角色名称")
    private List<String> roleName;

    @Schema(description = "账号注册时间")
    private String createTime;

    @Schema(description = "是否已设置本地登录密码（false 表示第三方快捷登录尚未设置密码）")
    private Boolean hasPassword;
}
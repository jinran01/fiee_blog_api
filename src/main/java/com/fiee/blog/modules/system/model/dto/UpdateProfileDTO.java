package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 接收修改个人基本资料的入参 DTO
 */
@Data
@Schema(description = "修改个人资料表单对象")
public class UpdateProfileDTO {

    @Schema(description = "用户昵称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "昵称不能为空")
    private String nickname;

    @Schema(description = "绑定手机号")
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @Schema(description = "密保邮箱")
    @Email(message = "邮箱格式不正确")
    private String email;

    @Schema(description = "头像存储相对路径 (Key)")
    private String avatar;
}
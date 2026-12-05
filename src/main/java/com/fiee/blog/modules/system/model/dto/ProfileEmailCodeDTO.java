package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 个人中心换绑邮箱 - 发送验证码请求 DTO
 */
@Data
@Schema(description = "个人中心换绑邮箱-发送验证码参数")
public class ProfileEmailCodeDTO {

    @NotBlank(message = "邮箱地址不能为空")
    @Email(message = "邮箱格式不正确")
    @Schema(description = "待绑定的新邮箱地址", example = "xxx@qq.com")
    private String email;
}

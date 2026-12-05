package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 个人中心换绑邮箱 - 校验验证码并更新邮箱请求 DTO
 */
@Data
@Schema(description = "个人中心换绑邮箱-校验并更新参数")
public class ProfileEmailBindDTO {

    @NotBlank(message = "邮箱地址不能为空")
    @Email(message = "邮箱格式不正确")
    @Schema(description = "待绑定的新邮箱地址", example = "xxx@qq.com")
    private String email;

    @NotBlank(message = "验证码不能为空")
    @Pattern(regexp = "^\\d{6}$", message = "验证码必须为 6 位数字")
    @Schema(description = "6位数字邮箱验证码", example = "123456")
    private String code;
}

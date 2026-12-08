package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 第三方登录用户首次设置本地登录账号与密码 DTO
 */
@Data
@Schema(description = "第三方用户首次设置本地登录凭证参数")
public class SetupCredentialsDTO {

    @Schema(description = "可选：自定义新的登录用户名（4-32位字母/数字/下划线/短横线，不传则保留当前用户名）")
    @Pattern(regexp = "^$|^[a-zA-Z0-9_-]{4,32}$", message = "用户名需为 4-32 位字母、数字、下划线或短横线")
    private String username;

    @Schema(description = "待设置的本地登录密码（6-20位）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "登录密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度必须在 6 至 20 个字符之间")
    private String newPassword;
}

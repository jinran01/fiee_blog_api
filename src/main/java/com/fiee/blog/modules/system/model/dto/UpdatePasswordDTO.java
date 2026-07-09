package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收密码修改的入参 DTO
 */
@Data
@Schema(description = "安全修改密码表单对象")
public class UpdatePasswordDTO {

    @Schema(description = "原密码 (旧密码)", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "旧密码不能为空")
    private String oldPassword;

    @Schema(description = "新密码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在 6 至 20 个字符之间")
    private String newPassword;
}
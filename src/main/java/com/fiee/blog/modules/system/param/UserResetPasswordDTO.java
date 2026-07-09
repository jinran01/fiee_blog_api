package com.fiee.blog.modules.system.param;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 接收管理员强行重置用户密码的 DTO 传输对象
 * 完美对应前端 resetUserPasswordAPI(id, password) 提交的 Payload
 */
@Data
@Schema(description = "管理员强行重置用户密码表单对象")
public class UserResetPasswordDTO {

    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用户ID不能为空")
    private Long id;

    @Schema(description = "新密码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 20, message = "新密码长度必须在 6 至 20 个字符之间")
    private String password;
}
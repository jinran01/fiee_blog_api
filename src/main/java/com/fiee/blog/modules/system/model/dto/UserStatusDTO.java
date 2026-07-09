package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 接收快速修改用户状态的参数 DTO
 * 完美对应前端 changeUserStatusAPI(id, status) 请求体 payload 结构
 */
@Data
@Schema(description = "快速修改用户状态表单对象")
public class UserStatusDTO {

    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用户ID不能为空")
    private Long id;

    @Schema(description = "状态值 (1:正常, 0:禁用)", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "状态值不能为空")
    private Integer status;
}
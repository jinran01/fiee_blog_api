package com.fiee.blog.modules.system.param;


import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色条件分页查询参数对象
 * 继承自统一的分页基础参数类 BasePageParam
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "角色条件分页查询参数对象")
public class RoleQueryParam extends BasePageParam {

    @Schema(description = "角色名称 (支持模糊检索)")
    private String roleName;

    @Schema(description = "角色唯一鉴权标识 (支持模糊检索)")
    private String roleCode;
}
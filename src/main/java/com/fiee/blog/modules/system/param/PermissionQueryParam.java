package com.fiee.blog.modules.system.param;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 权限过滤查询参数对象
 * 💡 说明：由于树形表格（Tree Table）在前端不分页，此处移除 BasePageParam 继承
 * 保留关键字检索字段，用于前端发起模糊搜索时，后端在内存中执行树枝剪枝算法过滤
 */
@Data
@Schema(description = "权限自关联树查询过滤条件")
public class PermissionQueryParam {

    @Schema(description = "权限名称 (支持模糊搜索)")
    private String name;

    @Schema(description = "权限标识码 (支持模糊搜索)")
    private String permissionCode;

    @Schema(description = "接口请求路径 (支持模糊搜索，如 /article、/sys/oss)")
    private String uri;

    @Schema(description = "HTTP 请求方式 (精确匹配，忽略大小写，支持 GET/POST/PUT/DELETE/*)")
    private String method;
}
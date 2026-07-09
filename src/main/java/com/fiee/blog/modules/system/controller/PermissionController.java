package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;

import com.fiee.blog.modules.system.entity.Permission;
import com.fiee.blog.modules.system.model.vo.PermissionTreeVO;
import com.fiee.blog.modules.system.param.PermissionQueryParam;
import com.fiee.blog.modules.system.service.PermissionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 权限标识自关联树控制层 API 
 */
@Tag(name = "新版权限资源树管理", description = "操作接口与按钮级权限树的分页检索、查重核对、保存与物理注销")
@RestController
@RequestMapping("/api/v1/sys/permission")
public class PermissionController {

    @Resource
    private PermissionService permissionService;

    @Operation(summary = "获取自关联嵌套权限树", description = "支持多维度复合模糊搜索，返回高内聚层级嵌套树结构，不分页")
    @GetMapping("/tree")
    public Result<List<PermissionTreeVO>> getPermissionTree(PermissionQueryParam queryParam) {
        return Result.success(permissionService.getPermissionTreeList(queryParam));
    }

    @Operation(summary = "获取排除叶子后的上级父节点下拉选择树", description = "常用于新增或编辑弹层表单指定 parentId")
    @GetMapping("/parent/tree")
    public Result<List<PermissionTreeVO>> getParentPermissionTree() {
        return Result.success(permissionService.getParentPermissionTree());
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("保存或编辑权限资源")
    @Operation(summary = "新增或更新权限标识符", description = "合并写入。若传入主键ID执行编辑，否则执行新增，内置清洗与查重拦截")
    @PostMapping("/save")
    public Result<Void> saveOrUpdatePermission(@Validated @RequestBody Permission permission) {
        permissionService.saveOrUpdatePermission(permission);
        return Result.success();
    }
    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("注销删除权限资源")
    @Operation(summary = "级联递归注销清除特定权限代码", description = "物理级联清理，会深度递归下线旗下所有后代权限")
    @DeleteMapping("/{id}")
    public Result<Void> deletePermission(
            @Parameter(description = "待删除的权限标识ID", required = true) @PathVariable("id") Long id) {
        permissionService.deletePermission(id);
        return Result.success();
    }
}
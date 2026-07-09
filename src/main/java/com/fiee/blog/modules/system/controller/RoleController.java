package com.fiee.blog.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;

import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.param.RoleQueryParam;
import com.fiee.blog.modules.system.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色管理控制器
 * 🎯 优化：彻底遵循 Thin Controller 规范，权限鉴权通过 Sa-Token 进行完美把手
 */
@Tag(name = "系统角色管理", description = "操作角色主体的分页、获取全量下拉列表、保存角色及分配菜单路由功能")
@RestController
@RequestMapping("/api/v1/sys/role")
public class RoleController {

    @Resource
    private RoleService roleService;

    @Operation(summary = "分页获取角色列表", description = "返回原生的 IPage 结构 (records, total, current, size)")
    @GetMapping("/page")
    public Result<IPage<Role>> getRolePage(RoleQueryParam queryParam) {
        return Result.success(roleService.getRolePage(queryParam));
    }

    @Operation(summary = "获取全量角色列表 (不分页)", description = "专用于分配用户时的全量下拉框反显")
    @GetMapping("/list")
    public Result<List<Role>> getRoleList() {
        return Result.success(roleService.getRoleList());
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("保存或编辑角色")
    @Operation(summary = "新增或编辑系统角色信息", description = "合并写入。若传入主键ID执行编辑修改，否则执行新增，内置高强度重名过滤")
    @PostMapping("/save")
    public Result<Void> saveOrUpdateRole(@Validated @RequestBody Role role) {
        roleService.saveOrUpdateRole(role);
        return Result.success();
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("物理级联删除角色")
    @Operation(summary = "级联物理删除角色主体", description = "级联级删除中间关联配置，保护数据库不受残留外键引用碎裂破坏")
    @DeleteMapping("/{id}")
    public Result<Void> deleteRole(
            @Parameter(description = "待删除角色ID", required = true) @PathVariable("id") Long id) {
        roleService.deleteRole(id);
        return Result.success();
    }

    @Operation(summary = "获取当前角色名下的菜单 ID 关联树", description = "供树形控件回显打勾反显渲染")
    @GetMapping("/menu/{roleId}")
    public Result<List<Long>> getRoleMenuIds(
            @Parameter(description = "角色主键ID", required = true) @PathVariable("roleId") Long roleId) {
        return Result.success(roleService.getRoleMenuIds(roleId));
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("分配角色菜单权限")
    @Operation(summary = "分配并保存指定角色的菜单路由树关联配置", description = "强事务保障。全覆盖覆盖算法：清理原绑定 ➡️ 灌入全新授权映射")
    @PostMapping("/menu/{roleId}")
    public Result<Void> saveRoleMenus(
            @Parameter(description = "待授权角色ID", required = true) @PathVariable("roleId") Long roleId,
            @Parameter(description = "全量打勾及半勾选菜单ID集合") @RequestBody List<Long> menuIds) {
        roleService.saveRoleMenus(roleId, menuIds);
        return Result.success();
    }

    /**
     * 🎯 核心升级：获取指定角色的权限代码绑定集
     * 对应前端 getRolePermissionIdsAPI
     */
    @Operation(summary = "获取当前角色名下的权限主键 ID 绑定集", description = "供树形控件回显打勾反显渲染")
    @GetMapping("/permission/{roleId}")
    public Result<List<Long>> getRolePermissionIds(
            @Parameter(description = "角色主键ID", required = true) @PathVariable("roleId") Long roleId) {
        return Result.success(roleService.getRolePermissionIds(roleId));
    }

    /**
     * 🎯 核心升级：重新分配覆盖角色的权限映射
     * 对应前端 saveRolePermissionsAPI
     */
    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("分配系统角色权限树")
    @Operation(summary = "分派并保存角色的权限资源树配置", description = "全覆盖算法：清理原关联 ➡️ 灌入全新授权映射")
    @PostMapping("/permission/{roleId}")
    public Result<Void> saveRolePermissions(
            @Parameter(description = "待授权角色ID", required = true) @PathVariable("roleId") Long roleId,
            @Parameter(description = "全量选中的权限ID集合") @RequestBody List<Long> permissionIds) {
        roleService.saveRolePermissions(roleId, permissionIds);
        return Result.success();
    }
}
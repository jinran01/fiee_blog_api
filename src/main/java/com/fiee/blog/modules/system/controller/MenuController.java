package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.entity.Menu;
import com.fiee.blog.modules.system.model.vo.MenuTreeVO;
import com.fiee.blog.modules.system.service.MenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sys/menu")
public class MenuController {

    @Autowired
    private MenuService menuService;

    /**
     * 查询登录用户所拥有的菜单
     * @return
     */
    @Operation(summary = "后台登录用户所拥有的菜单")
    @GetMapping("/user")
    public Result<List<MenuTreeVO>> getMyMenu() {
        List<MenuTreeVO> menuTree = menuService.getMyMenuTree();
        return Result.success(menuTree);
    }

    @Operation(summary = "获取系统全量菜单/权限树", description = "支持多条件筛选过滤并保持完美的嵌套树层级结构")
    @GetMapping("/tree")
    public Result<List<MenuTreeVO>> getMenuTree(
            @Parameter(description = "模糊匹配菜单名称") @RequestParam(value = "menuName", required = false) String menuName,
            @Parameter(description = "启用禁用状态") @RequestParam(value = "status", required = false) Integer status) {
        return Result.success(menuService.getMenuTreeList(menuName, status));
    }

    @Operation(summary = "获取上级选择树", description = "用于新增或编辑时快捷下拉树配置")
    @GetMapping("/parent/tree")
    public Result<List<MenuTreeVO>> getParentMenuTree() {
        return Result.success(menuService.getParentMenuTree());
    }

    @AccessLimit(maxCount = 3, seconds = 60)
    @Log("保存或更新菜单")
    @Operation(summary = "新增或更新菜单权限", description = "保存目录、菜单或按钮信息，防止闭环死循环死锁")
    @PostMapping("/save")
    public Result<Void> saveOrUpdateMenu(@Validated @RequestBody Menu menu) {
        menuService.saveOrUpdateMenu(menu);
        return Result.success();
    }

    @AccessLimit(maxCount = 5, seconds = 60)
    @Log("物理删除菜单")
    @Operation(summary = "根据 ID 级联物理删除菜单", description = "高危级联操作，同步递归清理当前节点下的所有子目录、子菜单和按钮权限")
    @DeleteMapping("/{id}")
    public Result<Void> deleteMenu(
            @Parameter(description = "待删除菜单ID", required = true) @PathVariable("id") Long id) {
        menuService.deleteMenu(id);
        return Result.success();
    }
}
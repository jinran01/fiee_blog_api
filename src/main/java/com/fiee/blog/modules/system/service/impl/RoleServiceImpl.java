package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.RoleMenu;
import com.fiee.blog.modules.system.entity.RolePermission;
import com.fiee.blog.modules.system.param.RoleQueryParam;
import com.fiee.blog.modules.system.service.RoleMenuService;
import com.fiee.blog.modules.system.service.RolePermissionService;
import com.fiee.blog.modules.system.service.RoleService;
import com.fiee.blog.modules.system.mapper.RoleMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
* @author FIEE
* @description 针对表【tb_role(角色信息表)】的数据库操作Service实现
* @createDate 2026-06-14 23:42:26
*/
@Service
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role>
    implements RoleService{
    @Autowired
    private RoleMenuService roleMenuService;
    @Autowired
    private RolePermissionService rolePermissionService;
    @Autowired
    private RbacAuthCacheService rbacAuthCacheService;
    /**
     * 条件复合物理分页查询角色列表
     * 🎯 已重构：直接返回 MyBatis-Plus 的 IPage 结果，契合前端 records & total 取值习惯
     */
    @Override
    public IPage<Role> getRolePage(RoleQueryParam queryParam) {
        // 1. 利用基类 BasePageParam 提供的方法快速生成 MyBatis-Plus 物理分页拦截对象
        Page<Role> page = queryParam.buildPage();
        LambdaQueryWrapper<Role> wrapper = new LambdaQueryWrapper<>();

        // 角色名称模糊检索
        if (queryParam.getRoleName() != null && !queryParam.getRoleName().trim().isEmpty()) {
            wrapper.like(Role::getRoleName, queryParam.getRoleName().trim());
        }
        // 角色唯一标识模糊检索
        if (queryParam.getRoleCode() != null && !queryParam.getRoleCode().trim().isEmpty()) {
            wrapper.like(Role::getRoleCode, queryParam.getRoleCode().trim());
        }

        wrapper.orderByDesc(Role::getCreateTime);

        // 2. 执行 MyBatis-Plus 物理分页
        IPage<Role> resultPage = this.page(page, wrapper);

        // 3. 1 条聚合 SQL 批量回填各角色绑定用户数（userCount），避免 N+1 查询
        List<Role> records = resultPage.getRecords();
        if (records != null && !records.isEmpty()) {
            List<Long> roleIds = records.stream()
                    .map(Role::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            Map<Long, Long> countMap = new HashMap<>();
            if (!roleIds.isEmpty()) {
                List<Map<String, Object>> rows = baseMapper.countUsersByRoleIds(roleIds);
                if (rows != null) {
                    for (Map<String, Object> row : rows) {
                        Object ridObj = row.get("roleId");
                        Object cntObj = row.get("cnt");
                        if (ridObj instanceof Number ridNum && cntObj instanceof Number cntNum) {
                            countMap.put(ridNum.longValue(), cntNum.longValue());
                        }
                    }
                }
            }
            for (Role role : records) {
                role.setUserCount(countMap.getOrDefault(role.getId(), 0L));
            }
        }
        return resultPage;
    }

    /**
     * 查询全量未分页的角色列表
     */
    @Override
    public List<Role> getRoleList() {
        return this.list(new LambdaQueryWrapper<Role>().orderByAsc(Role::getId));
    }

    /**
     * 写入保存校验，防重名和边界格式清洗
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateRole(Role role) {
        if (role.getRoleName() == null || role.getRoleName().trim().isEmpty()) {
            throw new BusinessException("提交失败：角色名称不能为空");
        }
        if (role.getRoleCode() == null || role.getRoleCode().trim().isEmpty()) {
            throw new BusinessException("提交失败：角色标识(Role Code)不能为空");
        }

        String trimmedName = role.getRoleName().trim();
        String trimmedCode = role.getRoleCode().trim().toLowerCase(); // 强制小写规范
        role.setRoleName(trimmedName);
        role.setRoleCode(trimmedCode);

        // 1. 拦截重复的 roleCode 标识，防止破坏数据库底层唯一约束
        LambdaQueryWrapper<Role> codeQuery = new LambdaQueryWrapper<Role>()
                .eq(Role::getRoleCode, trimmedCode);
        if (role.getId() != null) {
            codeQuery.ne(Role::getId, role.getId()); // 若是修改，排除当前行自身主键
        }
        if (this.count(codeQuery) > 0) {
            throw new BusinessException("操作受限：角色标识 \"" + trimmedCode + "\" 已经被占用");
        }

        // 2. 拦截重复的 roleName 角色名称
        LambdaQueryWrapper<Role> nameQuery = new LambdaQueryWrapper<Role>()
                .eq(Role::getRoleName, trimmedName);
        if (role.getId() != null) {
            nameQuery.ne(Role::getId, role.getId());
        }
        if (this.count(nameQuery) > 0) {
            throw new BusinessException("操作受限：角色名称 \"" + trimmedName + "\" 已经存在，请换一个名称");
        }

        boolean isUpdate = role.getId() != null;
        this.saveOrUpdate(role);
        // 角色编码或状态变更时刷新鉴权缓存
        rbacAuthCacheService.evictApiRoleRulesCache();
        if (isUpdate) {
            rbacAuthCacheService.evictUserRolesCacheByRoleId(role.getId());
        }
    }

    /**
     * 级联物理清理机制：级联清除多对多关联
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(Long id) {
        Role role = this.getById(id);
        if (role == null) {
            throw new BusinessException("删除受阻：当前角色数据流失或不存在");
        }

        // 🎯 核心点 1：内置超级管理员角色禁止删除
        String roleCode = role.getRoleCode();
        if ("admin".equalsIgnoreCase(roleCode) || "super_admin".equalsIgnoreCase(roleCode)) {
            throw new BusinessException(403, "系统安全保护：内置超级管理员角色不允许删除！");
        }

        // 🎯 核心点 2：存在有效绑定用户时禁止删除，防止破坏现有用户权限
        Long boundUserCount = baseMapper.countActiveUsersByRoleId(id);
        if (boundUserCount != null && boundUserCount > 0) {
            throw new BusinessException(400, "该角色下仍有 " + boundUserCount + " 位绑定用户，请先调整用户角色后再删除");
        }

        // 1. 清理 tb_role_menu 角色-菜单中间映射关系
        roleMenuService.remove(new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getRoleId, id));
        // 2. 清理 tb_role_permission 角色-权限资源中间映射关系
        rolePermissionService.remove(new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, id));
        // 3. 最终移除角色本身
        this.removeById(id);
        // 4. 清理鉴权路由规则缓存及受影响用户的角色缓存
        rbacAuthCacheService.evictApiRoleRulesCache();
        rbacAuthCacheService.evictUserRolesCacheByRoleId(id);
    }

    /**
     * 获取指定角色名下的全量绑定菜单 ID 列表
     */
    @Override
    public List<Long> getRoleMenuIds(Long roleId) {
        List<RoleMenu> roleMenus = roleMenuService.list(
                new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getRoleId, roleId)
        );
        return roleMenus.stream().map(RoleMenu::getMenuId).collect(Collectors.toList());
    }

    /**
     * 强事务覆盖授权机制 (先清空老关联 ➡️ 批量插新关联)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRoleMenus(Long roleId, List<Long> menuIds) {
        // 1. 前置验证角色存在性
        Role role = this.getById(roleId);
        if (role == null) {
            throw new BusinessException("配置失败：目标角色不存在");
        }

        // 2. 物理清除该角色原先名下的所有关联配置记录
        roleMenuService.remove(new LambdaQueryWrapper<RoleMenu>().eq(RoleMenu::getRoleId, roleId));

        // 3. 批量覆盖写入新绑定的菜单关联关系
        if (menuIds != null && !menuIds.isEmpty()) {
            for (Long menuId : menuIds) {
                if (menuId == null) {
                    continue;
                }
                RoleMenu roleMenu = new RoleMenu();
                roleMenu.setMenuId(menuId);
                roleMenu.setRoleId(roleId);
                roleMenuService.save(roleMenu);
            }
        }
    }

    /**
     * 🎯 实现：获取指定角色名下的全量绑定权限 ID 列表
     */
    @Override
    public List<Long> getRolePermissionIds(Long roleId) {
        List<RolePermission> rolePermissions = rolePermissionService.list(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId)
        );
        return rolePermissions.stream().map(RolePermission::getPermissionId).collect(Collectors.toList());
    }

    /**
     * 🎯 实现：强事务覆盖授权机制 (先清空老关联 ➡️ 批量插新关联)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRolePermissions(Long roleId, List<Long> permissionIds) {
        // 1. 前置验证角色存在性
        Role role = this.getById(roleId);
        if (role == null) {
            throw new BusinessException("配置失败：目标角色不存在");
        }

        // 2. 物理清除该角色原先名下的所有授权记录
        rolePermissionService.remove(new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId));

        // 3. 批量覆盖写入新绑定的角色权限
        if (permissionIds != null && !permissionIds.isEmpty()) {
            for (Long permissionId : permissionIds) {
                if (permissionId == null) {
                    continue;
                }
                RolePermission rp = new RolePermission();
                rp.setRoleId(roleId);
                rp.setPermissionId(permissionId);
                rolePermissionService.save(rp);
            }
        }
        // 4. 授权变更后立即失效接口权限规则缓存
        rbacAuthCacheService.evictApiRoleRulesCache();
    }
}





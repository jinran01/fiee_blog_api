package com.fiee.blog.modules.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.system.entity.Role;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.param.RoleQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_role(角色信息表)】的数据库操作Service
* @createDate 2026-06-14 23:42:26
*/
public interface RoleService extends IService<Role> {

    /**
     * 多条件模糊筛选并获取角色分页列表
     *
     * @param queryParam 筛选分页参数 (继承自 BasePageParam)
     * @return 物理分页封装
     */
    IPage<Role> getRolePage(RoleQueryParam queryParam);

    /**
     * 获取全量已启用的系统角色列表 (通常用作用户管理中的分配下拉列表)
     *
     * @return 角色全量集合
     */
    List<Role> getRoleList();

    /**
     * 安全保存或更新角色主体，内置去空格及双重重名防冲突拦截
     *
     * @param role 待入库角色实体
     */
    void saveOrUpdateRole(Role role);

    /**
     * 级联删除特定角色，并在强事务保障下安全切断用户及菜单的全部多对多映射
     *
     * @param id 待删除角色ID
     */
    void deleteRole(Long id);

    /**
     * 根据角色 ID 获取该角色当前绑定的全部菜单/权限主键 ID 集合
     *
     * @param roleId 角色ID
     * @return 菜单主键 ID 列表
     */
    List<Long> getRoleMenuIds(Long roleId);

    /**
     * 为特定角色覆盖授权，先清除老关联再建立新绑定 (支持半勾选父目录)
     *
     * @param roleId  角色ID
     * @param menuIds 最终打勾选中的菜单及权限 ID 集合
     */
    void saveRoleMenus(Long roleId, List<Long> menuIds);

    /**
     * 🎯 新增：根据角色 ID 获取该角色当前拥有的所有权限树主键 ID 集合
     *
     * @param roleId 角色ID
     * @return 权限 ID 列表
     */
    List<Long> getRolePermissionIds(Long roleId);

    /**
     * 🎯 新增：为特定角色重新分配覆盖权限，先清除历史绑定，再建立全新授权
     *
     * @param roleId        角色ID
     * @param permissionIds 权限 ID 集合 (含完全勾选和半勾选节点)
     */
    void saveRolePermissions(Long roleId, List<Long> permissionIds);
}

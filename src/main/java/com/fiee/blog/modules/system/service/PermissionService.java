package com.fiee.blog.modules.system.service;

import com.fiee.blog.modules.system.entity.Permission;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.model.vo.PermissionTreeVO;
import com.fiee.blog.modules.system.param.PermissionQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_permission(权限资源表)】的数据库操作Service
* @createDate 2026-06-14 23:42:47
*/
public interface PermissionService extends IService<Permission> {
    /**
     * 获取多级嵌套的权限资源树
     *
     * @param queryParam 过滤参数 (支持节点及后代分支联动筛选)
     * @return 嵌套权限树集合
     */
    List<PermissionTreeVO> getPermissionTreeList(PermissionQueryParam queryParam);

    /**
     * 获取排除叶子节点的纯权限目录树
     * 用于新增/编辑时选择上级父节点
     *
     * @return 目录树
     */
    List<PermissionTreeVO> getParentPermissionTree();

    /**
     * 安全保存或更新权限对象，内置防循环死锁校验及唯一键排重
     *
     * @param permission 权限实体
     */
    void saveOrUpdatePermission(Permission permission);

    /**
     * 强事务保障级联递归删除，安全切断其下的所有层级后代
     *
     * @param id 权限ID
     */
    void deletePermission(Long id);
}

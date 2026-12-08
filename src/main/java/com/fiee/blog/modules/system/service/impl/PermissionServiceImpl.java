package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.Permission;
import com.fiee.blog.modules.system.model.vo.PermissionTreeVO;
import com.fiee.blog.modules.system.param.PermissionQueryParam;
import com.fiee.blog.modules.system.service.PermissionService;
import com.fiee.blog.modules.system.mapper.PermissionMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fiee.blog.utils.RedisUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.fiee.blog.common.constant.CommonConstants.Redis.ALL_PERMISSION;

/**
 * @author FIEE
 * @description 针对表【tb_permission(权限资源表)】的数据库操作Service实现
 * @createDate 2026-06-14 23:42:47
 */
@Service
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, Permission>
        implements PermissionService {
    @Autowired
    private RedisUtils redisUtils;
    @Autowired
    private RbacAuthCacheService rbacAuthCacheService;

    /**
     * 获取全量嵌套过滤后的权限树
     */
    @Override
    public List<PermissionTreeVO> getPermissionTreeList(PermissionQueryParam queryParam) {
        List<Permission> allPermissions;
        //判断是否击中缓存
        if (redisUtils.get(ALL_PERMISSION) != null) {
            allPermissions = redisUtils.get(ALL_PERMISSION);
        } else {
            // 1. 读取数据库中全量平铺数据
            LambdaQueryWrapper<Permission> wrapper = new LambdaQueryWrapper<>();
            wrapper.orderByAsc(Permission::getId);
            allPermissions = this.list(wrapper);
            //存入缓存
            redisUtils.set(ALL_PERMISSION, allPermissions);
        }

        // 2. 递归构建基础完整树 (从根节点 0L 开始)
        List<PermissionTreeVO> fullTree = buildTree(allPermissions, 0L);

        // 3. 复合条件分支剪枝过滤（保留命中子节点的完整祖先链）
        if ((queryParam.getName() != null && !queryParam.getName().trim().isEmpty()) ||
                (queryParam.getPermissionCode() != null && !queryParam.getPermissionCode().trim().isEmpty()) ||
                (queryParam.getUri() != null && !queryParam.getUri().trim().isEmpty()) ||
                (queryParam.getMethod() != null && !queryParam.getMethod().trim().isEmpty())) {
            return filterTree(fullTree, queryParam.getName(), queryParam.getPermissionCode(),
                    queryParam.getUri(), queryParam.getMethod());
        }

        return fullTree;
    }

    /**
     * 获取供下拉菜单选择的上级选择树 (全量树，后续由前端下拉渲染)
     */
    @Override
    public List<PermissionTreeVO> getParentPermissionTree() {
        List<Permission> allPermissions = this.list(new LambdaQueryWrapper<Permission>().orderByAsc(Permission::getId));
        return buildTree(allPermissions, 0L);
    }

    /**
     * 写入保存校验，防死锁和防重名
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdatePermission(Permission permission) {
        if (permission.getName() == null || permission.getName().trim().isEmpty()) {
            throw new BusinessException("提交受阻：权限名称不能为空");
        }
        if (permission.getPermissionCode() == null || permission.getPermissionCode().trim().isEmpty()) {
            throw new BusinessException("提交受阻：权限唯一标识(Code)不能为空");
        }

        String trimmedName = permission.getName().trim();
        String trimmedCode = permission.getPermissionCode().trim().toLowerCase();

        permission.setName(trimmedName);
        permission.setPermissionCode(trimmedCode);

        // 1. 防死锁校验：上级父节点不能指向菜单本身
        if (permission.getId() != null && Objects.equals(permission.getId(), permission.getParentId())) {
            throw new BusinessException("配置错误：上级权限节点不能选择自身");
        }

        // 2. 撞库排重检测
        LambdaQueryWrapper<Permission> codeQuery = new LambdaQueryWrapper<Permission>()
                .eq(Permission::getPermissionCode, trimmedCode);
        if (permission.getId() != null) {
            codeQuery.ne(Permission::getId, permission.getId());
        }
        if (this.count(codeQuery) > 0) {
            throw new BusinessException("配置失败：权限唯一代码 \"" + trimmedCode + "\" 已经被注册");
        }

        // 填充规范化拦截方式
        if (permission.getMethod() == null || permission.getMethod().trim().isEmpty()) {
            permission.setMethod("*");
        } else {
            permission.setMethod(permission.getMethod().trim().toUpperCase());
        }

        if (permission.getUri() == null || permission.getUri().trim().isEmpty()) {
            permission.setUri("/**");
        } else {
            permission.setUri(permission.getUri().trim());
        }

        // 默认节点类型兼容：未显式传入 type 时，顶级节点默认 0(目录)，子节点默认 1(真实API)
        if (permission.getType() == null) {
            boolean isRoot = permission.getParentId() == null || permission.getParentId() == 0L;
            permission.setType(isRoot ? 0 : 1);
        }

        if (permission.getId() == null) {
            permission.setCreateTime(LocalDateTime.now());
        }
        permission.setUpdateTime(LocalDateTime.now());
        this.saveOrUpdate(permission);
        // 先写库，再删缓存，避免并发读回填脏数据
        redisUtils.delete(ALL_PERMISSION);
        rbacAuthCacheService.evictApiRoleRulesCache();
    }

    /**
     * 递归物理级联切断并删除
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePermission(Long id) {
        Permission permission = this.getById(id);
        if (permission == null) {
            throw new BusinessException("操作受限：该权限节点不存在");
        }

        // 递归深度清理其下的所有子项
        deleteChildrenRecursively(id);
        // 删除自身
        this.removeById(id);
        // 先写库，再删缓存
        redisUtils.delete(ALL_PERMISSION);
        rbacAuthCacheService.evictApiRoleRulesCache();
    }

    // ================== 辅助递归算法 ==================

    private List<PermissionTreeVO> buildTree(List<Permission> allPermissions, Long parentId) {
        List<PermissionTreeVO> tree = new ArrayList<>();
        for (Permission p : allPermissions) {
            if (Objects.equals(p.getParentId(), parentId)) {
                PermissionTreeVO vo = convertToVO(p);
                vo.setChildren(buildTree(allPermissions, p.getId()));
                tree.add(vo);
            }
        }
        return tree;
    }

    private List<PermissionTreeVO> filterTree(List<PermissionTreeVO> tree, String name, String code, String uri, String method) {
        List<PermissionTreeVO> filtered = new ArrayList<>();
        for (PermissionTreeVO node : tree) {
            boolean matches = true;
            if (name != null && !name.trim().isEmpty()) {
                matches = node.getName() != null && node.getName().toLowerCase().contains(name.trim().toLowerCase());
            }
            if (code != null && !code.trim().isEmpty()) {
                matches = matches && node.getPermissionCode() != null
                        && node.getPermissionCode().toLowerCase().contains(code.trim().toLowerCase());
            }
            if (uri != null && !uri.trim().isEmpty()) {
                matches = matches && node.getUri() != null
                        && node.getUri().toLowerCase().contains(uri.trim().toLowerCase());
            }
            if (method != null && !method.trim().isEmpty()) {
                matches = matches && node.getMethod() != null
                        && node.getMethod().trim().equalsIgnoreCase(method.trim());
            }

            // 递归筛选子枝
            List<PermissionTreeVO> filteredChildren = filterTree(node.getChildren(), name, code, uri, method);

            // 黄金保留定律：自身匹配或者任意子后代匹配，整条祖先链路存留
            if (matches || !filteredChildren.isEmpty()) {
                node.setChildren(filteredChildren);
                filtered.add(node);
            }
        }
        return filtered;
    }

    private void deleteChildrenRecursively(Long parentId) {
        List<Permission> children = this.list(new LambdaQueryWrapper<Permission>().eq(Permission::getParentId, parentId));
        for (Permission child : children) {
            deleteChildrenRecursively(child.getId());
            this.removeById(child.getId());
        }
    }

    private PermissionTreeVO convertToVO(Permission permission) {
        PermissionTreeVO vo = new PermissionTreeVO();
        BeanUtils.copyProperties(permission, vo);
        if (permission.getCreateTime() != null) {
            vo.setCreateTime(permission.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        return vo;
    }
}





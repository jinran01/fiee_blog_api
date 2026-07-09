package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.RolePermission;
import com.fiee.blog.modules.system.service.RolePermissionService;
import com.fiee.blog.modules.system.mapper.RolePermissionMapper;
import org.springframework.stereotype.Service;

/**
* @author FIEE
* @description 针对表【tb_role_permission(角色和权限关联表)】的数据库操作Service实现
* @createDate 2026-06-14 23:42:34
*/
@Service
public class RolePermissionServiceImpl extends ServiceImpl<RolePermissionMapper, RolePermission>
    implements RolePermissionService{

}





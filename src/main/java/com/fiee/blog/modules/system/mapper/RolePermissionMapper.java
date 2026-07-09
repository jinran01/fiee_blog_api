package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.RolePermission;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author FIEE
* @description 针对表【tb_role_permission(角色和权限关联表)】的数据库操作Mapper
* @createDate 2026-06-14 23:42:34
* @Entity com.fiee.blog.modules.system.entity.RolePermission
*/
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermission> {

}





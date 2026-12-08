package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.Role;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
* @author FIEE
* @description 针对表【tb_role(角色信息表)】的数据库操作Mapper
* @createDate 2026-06-14 23:42:26
* @Entity com.fiee.blog.modules.system.entity.Role
*/
@Mapper
public interface RoleMapper extends BaseMapper<Role> {

    /**
     * 批量统计各角色绑定的有效（未删除）用户数，避免 N+1 查询
     */
    List<Map<String, Object>> countUsersByRoleIds(@Param("roleIds") List<Long> roleIds);

    /**
     * 统计指定角色绑定的有效（未删除）用户数，供删除角色防误删校验使用
     */
    Long countActiveUsersByRoleId(@Param("roleId") Long roleId);
}





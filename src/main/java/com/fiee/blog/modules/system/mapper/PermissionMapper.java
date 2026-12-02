package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.Permission;
import com.fiee.blog.modules.system.model.dto.PermissionRoleRuleDTO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_permission(权限资源表)】的数据库操作Mapper
* @createDate 2026-06-14 23:42:47
* @Entity com.fiee.blog.modules.system.entity.Permission
*/
@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {
    // 获取该资源所需要的角色列表（已由缓存+Java路由匹配替代，保留兼容）
    List<String> selectRoleCodesByUri(@Param("uri")  String uri, @Param("method")  String method);

    /**
     * 查询所有真实 API 权限（type = 1）与有效角色（status = 1）的映射规则
     */
    List<PermissionRoleRuleDTO> selectAllPermissionRoleRules();
}





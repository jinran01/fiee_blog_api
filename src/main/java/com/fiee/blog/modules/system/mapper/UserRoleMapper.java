package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.UserRole;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author FIEE
* @description 针对表【tb_user_role(用户和角色关联表)】的数据库操作Mapper
* @createDate 2026-06-14 23:42:42
* @Entity com.fiee.blog.modules.system.entity.UserRole
*/
@Mapper
public interface UserRoleMapper extends BaseMapper<UserRole> {

}





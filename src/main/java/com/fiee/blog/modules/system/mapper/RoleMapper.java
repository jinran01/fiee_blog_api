package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.Role;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author FIEE
* @description 针对表【tb_role(角色信息表)】的数据库操作Mapper
* @createDate 2026-06-14 23:42:26
* @Entity com.fiee.blog.modules.system.entity.Role
*/
@Mapper
public interface RoleMapper extends BaseMapper<Role> {

}





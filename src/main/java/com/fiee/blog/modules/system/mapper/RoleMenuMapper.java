package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.RoleMenu;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author FIEE
* @description 针对表【tb_role_menu(角色与菜单的关联表)】的数据库操作Mapper
* @createDate 2026-06-16 19:11:11
* @Entity com.fiee.blog.modules.system.entity.RoleMenu
*/
@Mapper
public interface RoleMenuMapper extends BaseMapper<RoleMenu> {

}





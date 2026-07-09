package com.fiee.blog.modules.system.mapper;

import com.fiee.blog.modules.system.entity.Menu;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.system.model.vo.MenuTreeVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_menu(前端菜单路由表)】的数据库操作Mapper
* @createDate 2026-06-16 19:11:03
* @Entity com.fiee.blog.modules.system.entity.Menu
*/
@Mapper
public interface MenuMapper extends BaseMapper<Menu> {
    /**
     * 根据用户Id查询拥有的菜单
     * @param userId
     * @return
     */
    List<Menu> selectMenusByUserId(@Param("userId") Long userId);
}





package com.fiee.blog.modules.system.service;

import com.fiee.blog.modules.system.entity.Menu;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.model.vo.MenuTreeVO;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_menu(前端菜单路由表)】的数据库操作Service
* @createDate 2026-06-16 19:11:03
*/
public interface MenuService extends IService<Menu> {
    List<MenuTreeVO> getMyMenuTree();
    /**
     * 多条件过滤获取嵌套的菜单/权限树形列表
     *
     * @param menuName 过滤名称
     * @param status   过滤状态
     * @return 嵌套完整的 MenuTree 树
     */
    List<MenuTreeVO> getMenuTreeList(String menuName, Integer status);
    /**
     * 获取除按钮以外的纯菜单树
     * 通常用于新增/编辑时选择上级菜单
     *
     * @return 下拉树 VO 节点
     */
    List<MenuTreeVO> getParentMenuTree();

    /**
     * 安全创建或修改菜单，含名称和边界约束验证
     *
     * @param menu 菜单实体
     */
    void saveOrUpdateMenu(Menu menu);

    /**
     * 强事务安全级联物理删除菜单项及其名下的子目录与所有底层按钮权限
     *
     * @param id 菜单ID
     */
    void deleteMenu(Long id);
}

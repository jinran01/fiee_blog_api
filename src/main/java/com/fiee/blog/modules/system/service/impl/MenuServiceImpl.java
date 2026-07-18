package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.Menu;
import com.fiee.blog.modules.system.model.vo.MenuTreeVO;
import com.fiee.blog.modules.system.service.MenuService;
import com.fiee.blog.modules.system.mapper.MenuMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fiee.blog.utils.RedisUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.fiee.blog.common.constant.CommonConstants.Redis.ALL_MENU;

/**
 * @author FIEE
 * @description 针对表【tb_menu(前端菜单路由表)】的数据库操作Service实现
 * @createDate 2026-06-16 19:11:03
 */
@Service
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu>
        implements MenuService {
    @Autowired
    private MenuMapper menuMapper;
    @Autowired
    private RedisUtils redisUtils;

    @Override
    public List<MenuTreeVO> getMyMenuTree() {
        // 1. 获取当前登录用户ID
        long userId = StpUtil.getLoginIdAsLong();

        // 2. 特权逻辑：如果是超管(假设拥有 admin 角色)，直接查全表；否则按角色过滤
        List<Menu> rawMenus;
        if (StpUtil.hasRole("admin")) {
            rawMenus = this.list(new LambdaQueryWrapper<Menu>().eq(Menu::getIsHidden, 0)
                    .orderByAsc(Menu::getParentId, Menu::getSortNum));
        } else {
            rawMenus = menuMapper.selectMenusByUserId(userId);
        }

        // 3. 将 POJO 转换为 VO
        List<MenuTreeVO> menuVOList = rawMenus.stream().map(menu -> {
            MenuTreeVO vo = new MenuTreeVO();
            BeanUtils.copyProperties(menu, vo);
            return vo;
        }).collect(Collectors.toList());

        // 4. 构建树形结构 (递归方式)
        return buildMenuTree(menuVOList, 0L);
    }

    /**
     * 获取全量嵌套菜单树，支持对任意子节点的分支剪枝模糊匹配
     * 🎯 已适配：将 status 替换为 isHidden，将 sort 替换为 sortNum
     */
    @Override
    public List<MenuTreeVO> getMenuTreeList(String menuName, Integer isHidden) {
        List<Menu> allMenus;
        //判断是否击中缓存
        if (redisUtils.get(ALL_MENU) != null) {
            allMenus = redisUtils.get(ALL_MENU);
        } else {
            // 1. 先查出系统中未经过过滤的全量菜单（为了保证树的骨架结构在搜索时能被追溯还原）
            LambdaQueryWrapper<Menu> query = new LambdaQueryWrapper<>();
            query.orderByAsc(Menu::getSortNum); // 🎯 适配：使用 sortNum 排序
            allMenus = this.list(query);
            //存入缓存
            redisUtils.set(ALL_MENU, allMenus);
        }

        // 2. 利用递归算法建立基础完整树形
        List<MenuTreeVO> menuVOList = allMenus.stream().map(menu -> {
            MenuTreeVO vo = new MenuTreeVO();
            BeanUtils.copyProperties(menu, vo);
            return vo;
        }).toList();
        List<MenuTreeVO> treeVOS = buildMenuTree(menuVOList, 0L);
        // 3. 如果搜索框传入了过滤条件，执行递归剪枝算法，保留匹配节点及其通往根节点的完整链路
        if ((menuName != null && !menuName.trim().isEmpty()) || isHidden != null) {
            return filterTree(treeVOS, menuName, isHidden);
        }
        return treeVOS;
    }

    /**
     * 获取用于配置上级菜单的选择树
     * 🎯 已适配：由于 tb_menu 不再包含按钮(F)类型，这里移除 menuType 过滤，仅做全量菜单的树形组装即可
     */
    @Override
    public List<MenuTreeVO> getParentMenuTree() {
        LambdaQueryWrapper<Menu> query = new LambdaQueryWrapper<>();
        query.orderByAsc(Menu::getSortNum); // 🎯 适配：使用 sortNum 排序
        List<Menu> allMenus = this.list(query);
        List<MenuTreeVO> menuVOList = allMenus.stream().map(menu -> {
            MenuTreeVO vo = new MenuTreeVO();
            BeanUtils.copyProperties(menu, vo);
            return vo;
        }).toList();
        return buildMenuTree(menuVOList, 0L);
    }

    /**
     * 写入保存校验，限制死循环和基本路径清洗
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateMenu(Menu menu) {
        if (menu.getTitle() == null || menu.getTitle().trim().isEmpty()) {
            throw new BusinessException("提交受阻：菜单标题不能为空");
        }
        menu.setTitle(menu.getTitle().trim());

        // 防御式安全：不能选择自己作为自己的父菜单，防止构建树形结构时陷入无限死循环
        // 🎯 修复：使用 Objects.equals 进行安全比对
        if (menu.getId() != null && Objects.equals(menu.getId(), menu.getParentId())) {
            throw new BusinessException("配置错误：上级菜单不能选择菜单本身");
        }
        //更新菜单缓存
        redisUtils.delete(ALL_MENU);
        this.saveOrUpdate(menu);
    }

    /**
     * 强事务级联递归清理子节点（级联物理毁灭算法）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMenu(Long id) {
        Menu menu = this.getById(id);
        if (menu == null) {
            throw new BusinessException("删除受限：目标菜单不复存在");
        }

        // 1. 递归深度搜寻并清除名下所有的层级子项
        deleteChildrenRecursively(id);
        //更新菜单缓存
        redisUtils.delete(ALL_MENU);
        // 2. 清除根节点自身
        this.removeById(id);
    }


    // 辅助算法：分支树检索保留和智能剪枝
    // 🎯 已适配：将 status 检索重构为 isHidden 检索
    private List<MenuTreeVO> filterTree(List<MenuTreeVO> tree, String menuName, Integer isHidden) {
        List<MenuTreeVO> filteredList = new ArrayList<>();
        for (MenuTreeVO node : tree) {
            boolean matches = true;
            if (menuName != null && !menuName.trim().isEmpty()) {
                matches = node.getTitle().toLowerCase().contains(menuName.trim().toLowerCase());
            }
            if (isHidden != null) {
                // 🎯 修复：使用 Objects.equals 代替 node.getIsHidden().equals(isHidden)
                // 预防 getIsHidden() 属性可能为 null 导致的 NPE
                matches = matches && Objects.equals(node.getIsHidden(), isHidden);
            }
            // 深度递归检索子项
            List<MenuTreeVO> filteredChildren = filterTree(node.getChildren(), menuName, isHidden);

            // 💡 黄金保留守则：如果当前节点自身被击中，或者其任何子级、孙子级分支中有人被击中，保留此链路
            if (matches || !filteredChildren.isEmpty()) {
                node.setChildren(filteredChildren);
                filteredList.add(node);
            }
        }
        return filteredList;
    }

    // 辅助算法：递归删除子节点，防止残留脏数据孤岛
    private void deleteChildrenRecursively(Long parentId) {
        List<Menu> children = this.list(new LambdaQueryWrapper<Menu>().eq(Menu::getParentId, parentId));
        for (Menu child : children) {
            deleteChildrenRecursively(child.getId());
            this.removeById(child.getId());
        }
    }

    /**
     * 递归构建菜单树
     */
    private List<MenuTreeVO> buildMenuTree(List<MenuTreeVO> menuList, Long parentId) {
        List<MenuTreeVO> tree = new ArrayList<>();
        for (MenuTreeVO menu : menuList) {
            if (menu.getParentId().equals(parentId)) {
                // 找到了子节点，继续向下递归寻找它的子节点
                menu.setChildren(buildMenuTree(menuList, menu.getId()));
                tree.add(menu);
            }
        }
        return tree;
    }
//    private MenuTreeVO convertToVO(Menu menu) {
//        MenuTreeVO vo = new MenuTreeVO();
//        BeanUtils.copyProperties(menu, vo);
//        return vo;
//    }
}





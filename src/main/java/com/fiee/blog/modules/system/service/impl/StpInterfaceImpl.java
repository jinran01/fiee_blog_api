package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.stp.StpInterface;
import com.fiee.blog.modules.system.mapper.UserMapper;
import com.fiee.blog.modules.system.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;

/**
 * 自定义权限验证接口扩展
 */
@Component
public class StpInterfaceImpl implements StpInterface {
    @Autowired
    private UserService userService;
    @Autowired
    private UserMapper userMapper;


    /**
     * 返回一个账号所拥有的权限码集合 
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        // 1. 实际开发中，应该通过 loginId（用户ID）去数据库查询该用户拥有的权限
        // Long userId = Long.valueOf(loginId.toString());
        // return dbMapper.selectPermissionsByUserId(userId);

        List<String> permissions = new ArrayList<>();
        long id = Long.parseLong(loginId.toString());
        
        // 模拟硬编码测试数据
        if (id == 10001L) {
            // 假设 10001 是超级管理员，拥有所有权限
            permissions.add("*"); 
        } else if (id == 10002L) {
            // 假设 10002 是普通作者，只能发文章和修改自己的文章
            permissions.add("article:publish");
            permissions.add("article:update");
        }
        return permissions;
    }

    /**
     * 返回一个账号所拥有的角色标识集合 (权限与角色双重鉴权时会用到)
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
//        List<String> roles;
        Long id = Long.parseLong(loginId.toString());
        // 查询该用户角色列表
        return userMapper.selectRoleCodesByUserId(id);
    }
}
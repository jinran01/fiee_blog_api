package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.stp.StpInterface;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 自定义权限验证接口扩展
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    @Autowired
    private RbacAuthCacheService rbacAuthCacheService;

    /**
     * 返回一个账号所拥有的权限码集合（当前系统采用基于 URI + Role 的动态鉴权）
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return Collections.emptyList();
    }

    /**
     * 返回一个账号所拥有的角色标识集合（优先走 Redis 缓存）
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long id = Long.parseLong(loginId.toString());
        return rbacAuthCacheService.getUserRoles(id);
    }
}
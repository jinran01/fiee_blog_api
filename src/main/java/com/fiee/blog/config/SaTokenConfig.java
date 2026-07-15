package com.fiee.blog.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaHttpMethod;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import com.fiee.blog.modules.system.mapper.PermissionMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;


import java.util.List;


@Configuration
public class SaTokenConfig implements WebMvcConfigurer {
    @Autowired
    private PermissionMapper permissionMapper;
    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(new SaInterceptor(handle -> {
            // 1. 基础安全：所有接口必须先登录
            SaRouter.match("/**")
                    .notMatch("/api/v1/sys/login", "/api/v1/sys/register","/favicon.ico",
                            "/swagger-ui.html",
                            "/swagger-ui/**",
                            "/v3/api-docs/**",
                            "/webjars/**",
                            "/doc.html",
                            "/api/v1/public/**",
                            "/feed")
                    .check(r -> StpUtil.checkLogin());

            // 2. 基于【角色】的动态鉴权逻辑
            SaRouter.match("/**")
                    .notMatch("/api/v1/sys/login", "/api/v1/sys/register","/favicon.ico", "/error","/api/v1/public/**","/feed")
                    .check(r -> {
                        // 获取当前请求的路径
                        String currentPath = SaHolder.getRequest().getRequestPath();
                        String method = SaHolder.getRequest().getMethod();
                        // 从 Redis 中查询这个路径需要的【角色标识】
                        // 实际开发：String requireRole = redisService.getHash("SysApiRoleMap", currentPath);
                        List<String> requireRoles = mockGetRolesFromRedis(currentPath,method);
                        // 2. 核心改动：如果该资源在数据库里【没有任何角色关联】
                        if (requireRoles == null || requireRoles.isEmpty()) {

                            // 【策略 A：绝对拒绝】任何人都不允许访问（包括登录用户）
                            // throw new cn.dev33.satoken.exception.NotRoleException("该资源未配置权限，拒绝访问", "none");

                            // 【策略 B：超管特权兜底（最推荐）】
                            // 如果当前登录的人没有 admin 角色，直接抛出异常拦截；如果是 admin 则放行
                            if (!StpUtil.hasRole("admin")) {
                                throw new NotRoleException("资源未公开且您非超级管理员，拒绝访问", "admin");
                            }

                            return; // 如果是 admin 角色，直接结束本次检查放行
                        }
                        // 3. 资源配置了角色，按正常的 OR 关系动态鉴权
                        StpUtil.checkRoleOr(requireRoles.toArray(new String[0]));
                    });
        })).addPathPatterns("/**");
    }


    private List<String> mockGetRolesFromRedis(String path,String method) {
//        List<String> roles;
        // TODO 实现存放进Redis
        List<String> roles = permissionMapper.selectRoleCodesByUri(path, method);
        if (roles != null || !roles.isEmpty()) {
            return roles;
        }
        return null;
    }
}
package com.fiee.blog.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import com.fiee.blog.modules.system.service.impl.RbacAuthCacheService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    private static final String[] PUBLIC_WHITELIST = {
            "/api/v1/sys/login",
            "/api/v1/sys/register",
            "/favicon.ico",
            "/error",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/webjars/**",
            "/doc.html",
            "/api/v1/public/**",
            "/api/v1/chat",
            "/ws/chat",
            "/feed"
    };

    @Autowired
    private RbacAuthCacheService rbacAuthCacheService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
            // 1. 基础安全：所有非白名单接口必须先登录
            SaRouter.match("/**")
                    .notMatch(PUBLIC_WHITELIST)
                    .check(r -> StpUtil.checkLogin());

            // 2. 基于【角色】的动态鉴权逻辑（Redis 缓存 + Spring AntPathMatcher 最优匹配）
            // 注：/api/v1/sys/logout 只需登录即可调用，不应被角色权限拦截导致无法登出
            SaRouter.match("/**")
                    .notMatch(PUBLIC_WHITELIST)
                    .notMatch("/api/v1/sys/logout")
                    .check(r -> {
                        String currentPath = SaHolder.getRequest().getRequestPath();
                        String method = SaHolder.getRequest().getMethod();
                        List<String> requireRoles = rbacAuthCacheService.getRequiredRoles(currentPath, method);

                        // 如果该资源未在权限表中配置任何角色关联，默认仅超管 admin 放行
                        if (requireRoles == null || requireRoles.isEmpty()) {
                            if (!StpUtil.hasRole("admin")) {
                                throw new NotRoleException("资源未公开且您非超级管理员，拒绝访问", "admin");
                            }
                            return;
                        }
                        // 资源配置了角色，按 OR 关系动态鉴权
                        StpUtil.checkRoleOr(requireRoles.toArray(new String[0]));
                    });
        })).addPathPatterns("/**");
    }
}
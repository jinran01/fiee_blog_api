package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.mapper.PermissionMapper;
import com.fiee.blog.modules.system.mapper.UserMapper;
import com.fiee.blog.modules.system.mapper.UserRoleMapper;
import com.fiee.blog.modules.system.model.dto.PermissionRoleRuleDTO;
import com.fiee.blog.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.AntPathMatcher;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * RBAC 动态鉴权缓存服务
 * 1. 缓存全量真实 API 权限规则（tb_permission.type = 1），在 Java 侧按“精确优先 + 最优特异性”匹配路由
 * 2. 缓存用户角色列表，避免每次请求重复查询 MySQL
 * 3. 提供统一的缓存失效方法供权限/角色/用户变更时调用
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RbacAuthCacheService {

    private static final long CACHE_TTL_MINUTES = 30L;

    private final PermissionMapper permissionMapper;
    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RedisUtils redisUtils;

    private final AntPathMatcher antPathMatcher = new AntPathMatcher();

    /**
     * 获取请求路径 + 方法所需的角色标识列表
     * 匹配优先级：
     * 1. 精确 HTTP Method 优先于通配符 "*"
     * 2. 精确静态 URI 优先于动态模式（如 /api/v1/user/list 优先于 /api/v1/user/{id}）
     * 3. 动态模式按 AntPathMatcher.getPatternComparator(path) 特异性排序，只取最具体的一条模式
     */
    public List<String> getRequiredRoles(String path, String method) {
        if (path == null || path.isEmpty()) {
            return Collections.emptyList();
        }
        List<PermissionRoleRuleDTO> allRules = loadApiRoleRules();
        if (allRules.isEmpty()) {
            return Collections.emptyList();
        }

        String normalizedMethod = method != null ? method.trim().toUpperCase(Locale.ROOT) : "*";
        List<PermissionRoleRuleDTO> exactMethodRules = new ArrayList<>();
        List<PermissionRoleRuleDTO> wildcardMethodRules = new ArrayList<>();

        for (PermissionRoleRuleDTO rule : allRules) {
            if (rule == null || rule.getUri() == null || rule.getRoleCode() == null) {
                continue;
            }
            String ruleMethod = rule.getMethod() != null ? rule.getMethod().trim().toUpperCase(Locale.ROOT) : "*";
            if (normalizedMethod.equals(ruleMethod)) {
                exactMethodRules.add(rule);
            } else if ("*".equals(ruleMethod)) {
                wildcardMethodRules.add(rule);
            }
        }

        List<String> matched = matchBestPatternRoles(exactMethodRules, path);
        if (!matched.isEmpty()) {
            return matched;
        }
        return matchBestPatternRoles(wildcardMethodRules, path);
    }

    /**
     * 获取指定用户拥有的角色编码集合（带 Redis 缓存）
     */
    public List<String> getUserRoles(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        String cacheKey = CommonConstants.Redis.USER_ROLES_PREFIX + userId;
        List<String> cached = redisUtils.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        List<String> roles = userMapper.selectRoleCodesByUserId(userId);
        List<String> safeRoles = (roles != null) ? new ArrayList<>(roles) : new ArrayList<>();
        redisUtils.set(cacheKey, safeRoles, CACHE_TTL_MINUTES, TimeUnit.MINUTES);
        return safeRoles;
    }

    /**
     * 清理全量 API 权限规则缓存
     */
    public void evictApiRoleRulesCache() {
        redisUtils.delete(CommonConstants.Redis.API_ROLE_RULES_KEY);
    }

    /**
     * 清理指定用户的角色缓存
     */
    public void evictUserRolesCache(Long userId) {
        if (userId != null) {
            redisUtils.delete(CommonConstants.Redis.USER_ROLES_PREFIX + userId);
        }
    }

    /**
     * 清理持有某角色的所有用户的角色缓存（避免使用 KEYS *）
     */
    public void evictUserRolesCacheByRoleId(Long roleId) {
        if (roleId == null) {
            return;
        }
        List<UserRole> userRoles = userRoleMapper.selectList(
                new LambdaQueryWrapper<UserRole>().eq(UserRole::getRoleId, roleId)
        );
        if (userRoles == null || userRoles.isEmpty()) {
            return;
        }
        List<String> keys = userRoles.stream()
                .map(UserRole::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .map(uid -> CommonConstants.Redis.USER_ROLES_PREFIX + uid)
                .collect(Collectors.toList());
        if (!keys.isEmpty()) {
            redisUtils.delete(keys);
        }
    }

    private List<PermissionRoleRuleDTO> loadApiRoleRules() {
        List<PermissionRoleRuleDTO> cached = redisUtils.get(CommonConstants.Redis.API_ROLE_RULES_KEY);
        if (cached != null) {
            return cached;
        }
        List<PermissionRoleRuleDTO> rules = permissionMapper.selectAllPermissionRoleRules();
        List<PermissionRoleRuleDTO> safeRules = (rules != null) ? new ArrayList<>(rules) : new ArrayList<>();
        redisUtils.set(CommonConstants.Redis.API_ROLE_RULES_KEY, safeRules, CACHE_TTL_MINUTES, TimeUnit.MINUTES);
        return safeRules;
    }

    private List<String> matchBestPatternRoles(List<PermissionRoleRuleDTO> candidates, String path) {
        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }

        // 1. 静态精确路径优先（O(n) 直接命中，彻底杜绝被 /{id} 等动态路由污染）
        Set<String> exactRoles = new LinkedHashSet<>();
        for (PermissionRoleRuleDTO rule : candidates) {
            if (path.equals(rule.getUri())) {
                exactRoles.add(rule.getRoleCode());
            }
        }
        if (!exactRoles.isEmpty()) {
            return new ArrayList<>(exactRoles);
        }

        // 2. 动态模式匹配：按 pattern 分组收集对应的角色集合
        Map<String, Set<String>> patternRolesMap = new LinkedHashMap<>();
        for (PermissionRoleRuleDTO rule : candidates) {
            String pattern = rule.getUri();
            if (antPathMatcher.match(pattern, path)) {
                patternRolesMap.computeIfAbsent(pattern, k -> new LinkedHashSet<>())
                        .add(rule.getRoleCode());
            }
        }
        if (patternRolesMap.isEmpty()) {
            return Collections.emptyList();
        }

        // 3. 使用 Spring 原生特异性比较器，只取最具体的那一条模式
        List<String> matchedPatterns = new ArrayList<>(patternRolesMap.keySet());
        matchedPatterns.sort(antPathMatcher.getPatternComparator(path));
        String bestPattern = matchedPatterns.get(0);
        return new ArrayList<>(patternRolesMap.get(bestPattern));
    }
}

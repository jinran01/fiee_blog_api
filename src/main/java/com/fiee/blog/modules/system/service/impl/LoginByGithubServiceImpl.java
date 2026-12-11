package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.entity.UserOauth;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.mapper.UserOauthMapper;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.service.RoleService;
import com.fiee.blog.modules.system.service.UserRoleService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.IpUtils;
import com.fiee.blog.utils.RedisUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class LoginByGithubServiceImpl {

    private static final String PROVIDER_GITHUB = "github";

    private final RoleService roleService;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final UserOauthMapper userOauthMapper;
    private final RedisUtils redisUtils;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${oauth.github.client-id}")
    private String clientId;

    @Value("${oauth.github.client-secret}")
    private String clientSecret;

    public LoginByGithubServiceImpl(RoleService roleService,
                                    UserService userService,
                                    UserRoleService userRoleService,
                                    UserOauthMapper userOauthMapper,
                                    RedisUtils redisUtils,
                                    RestTemplate restTemplate,
                                    ObjectMapper objectMapper) {
        this.roleService = roleService;
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.userOauthMapper = userOauthMapper;
        this.redisUtils = redisUtils;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public RespLoginVO githubLogin(Map<String, String> param) {
        String code = param != null ? param.get("code") : null;
        if (code == null || code.isBlank()) {
            throw new BusinessException(400, "GitHub 授权码(code)不能为空");
        }
        // 若前端携带了由 /api/v1/public/auth/state 签发的 state，则在 Redis 中原子校验并一次性消费
        String state = param.get("state");
        if (state != null && !state.isBlank()) {
            Boolean valid = redisUtils.delete(CommonConstants.Redis.OAUTH_STATE_PREFIX + state.trim());
            if (!Boolean.TRUE.equals(valid)) {
                throw new BusinessException(400, "登录授权状态已失效或无效，请重新发起 GitHub 登录");
            }
        }

        try {
            // A. 用 code 换取 GitHub 的 access_token
            String tokenUrl = "https://github.com/login/oauth/access_token";
            Map<String, String> tokenParams = new HashMap<>();
            tokenParams.put("client_id", clientId);
            tokenParams.put("client_secret", clientSecret);
            tokenParams.put("code", code);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Accept", "application/json");

            ResponseEntity<String> response = restTemplate.postForEntity(
                    tokenUrl, new HttpEntity<>(tokenParams, headers), String.class);
            JsonNode tokenJson = objectMapper.readTree(response.getBody());
            JsonNode accessTokenNode = tokenJson.get("access_token");
            if (accessTokenNode == null || accessTokenNode.asText().isBlank()) {
                log.warn("GitHub OAuth 换取 token 失败，响应内容: {}", response.getBody());
                throw new BusinessException(401, "GitHub 授权已失效或无效，请重新登录");
            }
            String accessToken = accessTokenNode.asText();

            // B. 用 access_token 换取用户开放资源
            String userUrl = "https://api.github.com/user";
            HttpHeaders userHeaders = new HttpHeaders();
            userHeaders.setBearerAuth(accessToken);

            ResponseEntity<String> userResponse = restTemplate.exchange(
                    userUrl, HttpMethod.GET, new HttpEntity<>(userHeaders), String.class);
            JsonNode userJson = objectMapper.readTree(userResponse.getBody());
            JsonNode idNode = userJson.get("id");
            if (idNode == null || idNode.asText().isBlank()) {
                throw new BusinessException(401, "获取 GitHub 用户信息失败");
            }

            String githubId = idNode.asText();
            String githubLogin = userJson.path("login").asText("");
            String nickname = !githubLogin.isBlank() ? githubLogin : "github_" + githubId;
            String avatarUrl = userJson.path("avatar_url").asText("");

            String clientIp = resolveClientIp();

            // C. 优先通过 tb_user_oauth 绑定表定位用户（解耦 githubId 与 username）
            User user = findUserByOauthOrLegacy(githubId);
            if (user == null) {
                user = new User();
                // 优先采用可读的 GitHub 登录名（重名自动追加短随机后缀），不再把数字 ID 塞进 username
                user.setUsername(generateUniqueGithubUsername(githubLogin));
                user.setNickname(nickname);
                user.setAvatar(avatarUrl);
                user.setLoginType(3);
                user.setStatus(1);
                user.setHasPassword(0);
                String unguessablePwd = UUID.randomUUID().toString() + UUID.randomUUID();
                user.setPassword(BCrypt.hashpw(unguessablePwd, BCrypt.gensalt()));
                user.setLoginIp(clientIp);
                user.setLastLoginTime(LocalDateTime.now());
                userService.save(user);

                // 写入第三方绑定关系
                saveOauthBinding(user.getId(), githubId);

                // 分配默认普通用户角色
                Role role = roleService.getOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "user"));
                if (role != null) {
                    UserRole userRole = new UserRole();
                    userRole.setUserId(user.getId());
                    userRole.setRoleId(role.getId());
                    userRoleService.save(userRole);
                }
            } else {
                if (user.getStatus() != null && user.getStatus() == 0) {
                    throw new BusinessException(403, "该账号已被禁用，请联系管理员");
                }
                user.setLoginIp(clientIp);
                user.setLastLoginTime(LocalDateTime.now());
                userService.updateById(user);
            }

            // D. 执行 Sa-Token 登录并组装返回体（附带角色列表与管理员标识）
            StpUtil.login(user.getId());
            java.util.List<String> roles = StpUtil.getRoleList();
            boolean isAdmin = roles != null && roles.stream().anyMatch("admin"::equalsIgnoreCase);
            return new RespLoginVO(
                    StpUtil.getTokenValue(),
                    user.getUsername(),
                    user.getNickname(),
                    user.getAvatar(),
                    user.getEmail() != null ? user.getEmail() : "",
                    user.getPhone() != null ? user.getPhone() : "",
                    isAdmin,
                    roles != null ? roles : java.util.Collections.emptyList()
            );
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("❌ GitHub 第三方登录异常", e);
            throw new BusinessException(500, "GitHub 登录失败，请稍后重试");
        }
    }

    private User findUserByOauthOrLegacy(String githubId) {
        UserOauth oauth = userOauthMapper.selectOne(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getProvider, PROVIDER_GITHUB)
                .eq(UserOauth::getProviderUserId, githubId)
                .last("LIMIT 1"));
        if (oauth != null) {
            User boundUser = userService.getOne(new LambdaQueryWrapper<User>()
                    .eq(User::getId, oauth.getUserId())
                    .eq(User::getIsDeleted, 0));
            if (boundUser != null) {
                return boundUser;
            }
        }
        User legacyUser = userService.getOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, githubId)
                .eq(User::getIsDeleted, 0));
        if (legacyUser != null) {
            saveOauthBinding(legacyUser.getId(), githubId);
            return legacyUser;
        }
        return null;
    }

    private void saveOauthBinding(Long userId, String githubId) {
        UserOauth binding = new UserOauth();
        binding.setUserId(userId);
        binding.setProvider(PROVIDER_GITHUB);
        binding.setProviderUserId(githubId);
        binding.setCreateTime(LocalDateTime.now());
        try {
            userOauthMapper.insert(binding);
        } catch (DuplicateKeyException ignored) {
        }
    }

    private String generateUniqueGithubUsername(String githubLogin) {
        String base = githubLogin != null ? githubLogin.replaceAll("[^a-zA-Z0-9_-]", "") : "";
        if (base.length() > 20) {
            base = base.substring(0, 20);
        }
        if (base.length() >= 4) {
            if (userService.count(new LambdaQueryWrapper<User>().eq(User::getUsername, base)) == 0) {
                return base;
            }
            for (int i = 0; i < 6; i++) {
                String candidate = base + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 4);
                if (userService.count(new LambdaQueryWrapper<User>().eq(User::getUsername, candidate)) == 0) {
                    return candidate;
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            String candidate = "gh_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
            if (userService.count(new LambdaQueryWrapper<User>().eq(User::getUsername, candidate)) == 0) {
                return candidate;
            }
        }
        return "gh_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String resolveClientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "127.0.0.1" : IpUtils.getIpAddress(attributes.getRequest());
    }
}

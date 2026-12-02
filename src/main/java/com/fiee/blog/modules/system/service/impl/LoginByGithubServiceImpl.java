package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.service.RoleService;
import com.fiee.blog.modules.system.service.UserRoleService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.IpUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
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

    private final RoleService roleService;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${oauth.github.client-id}")
    private String clientId;

    @Value("${oauth.github.client-secret}")
    private String clientSecret;

    public LoginByGithubServiceImpl(RoleService roleService,
                                    UserService userService,
                                    UserRoleService userRoleService,
                                    RestTemplate restTemplate,
                                    ObjectMapper objectMapper) {
        this.roleService = roleService;
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public RespLoginVO githubLogin(Map<String, String> param) {
        String code = param != null ? param.get("code") : null;
        if (code == null || code.isBlank()) {
            throw new BusinessException(400, "GitHub 授权码(code)不能为空");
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
            String nickname = userJson.path("login").asText("github_" + githubId);
            String avatarUrl = userJson.path("avatar_url").asText("");

            String clientIp = resolveClientIp();

            // C. 查询或自动注册本地账号（事务保障用户与默认角色原子写入）
            User user = userService.getOne(new LambdaQueryWrapper<User>().eq(User::getUsername, githubId));
            if (user == null) {
                user = new User();
                user.setUsername(githubId);
                user.setNickname(nickname);
                user.setAvatar(avatarUrl);
                user.setLoginType(3);
                user.setStatus(1);
                // 使用高熵随机串做 BCrypt 哈希，彻底杜绝第三方账号被弱密码 "123456" 碰撞接管
                String unguessablePwd = UUID.randomUUID().toString() + UUID.randomUUID();
                user.setPassword(BCrypt.hashpw(unguessablePwd, BCrypt.gensalt()));
                user.setLoginIp(clientIp);
                user.setLastLoginTime(LocalDateTime.now());
                userService.save(user);

                // 为新用户分配默认普通用户角色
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

            // D. 执行 Sa-Token 登录并组装返回体（使用同一 user 变量，避免首次登录 NPE）
            StpUtil.login(user.getId());
            return new RespLoginVO(
                    StpUtil.getTokenValue(),
                    user.getUsername(),
                    user.getNickname(),
                    user.getAvatar(),
                    user.getEmail() != null ? user.getEmail() : "",
                    user.getPhone() != null ? user.getPhone() : ""
            );
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("❌ GitHub 第三方登录异常", e);
            throw new BusinessException(500, "GitHub 登录失败，请稍后重试");
        }
    }

    private String resolveClientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "127.0.0.1" : IpUtils.getIpAddress(attributes.getRequest());
    }
}

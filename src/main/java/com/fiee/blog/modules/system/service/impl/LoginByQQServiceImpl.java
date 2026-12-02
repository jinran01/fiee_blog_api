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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class LoginByQQServiceImpl {

    private final UserService userService;
    private final UserRoleService userRoleService;
    private final RoleService roleService;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${oauth.qq.client-id}")
    private String clientId;

    @Value("${oauth.qq.client-secret}")
    private String clientSecret;

    @Value("${oauth.qq.redirect-uri}")
    private String redirectUri;

    public LoginByQQServiceImpl(UserService userService,
                                UserRoleService userRoleService,
                                RoleService roleService,
                                RestTemplate restTemplate,
                                ObjectMapper objectMapper) {
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.roleService = roleService;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public RespLoginVO qqLogin(Map<String, String> param) throws Exception {
        String code = param != null ? param.get("code") : null;
        if (code == null || code.isBlank()) {
            throw new BusinessException(400, "QQ 授权码(code)不能为空");
        }

        // 1. 获取 Access Token
        String tokenUrl = "https://graph.qq.com/oauth2.0/token?grant_type=authorization_code&client_id=" + clientId +
                "&client_secret=" + clientSecret + "&code=" + code + "&redirect_uri=" + redirectUri;
        String tokenResponse = restTemplate.getForObject(tokenUrl, String.class);
        if (tokenResponse == null || !tokenResponse.contains("access_token=")) {
            log.warn("QQ OAuth 换取 token 失败，响应内容: {}", tokenResponse);
            throw new BusinessException(401, "QQ 授权已失效或无效，请重新登录");
        }
        String accessToken = tokenResponse.split("&")[0].split("=")[1];

        // 2. 获取 OpenID (QQ 唯一标识)
        String openIdUrl = "https://graph.qq.com/oauth2.0/me?access_token=" + accessToken;
        String openIdResponse = restTemplate.getForObject(openIdUrl, String.class);
        if (openIdResponse == null || !openIdResponse.contains("{")) {
            throw new BusinessException(401, "获取 QQ OpenID 失败");
        }
        String openIdJson = openIdResponse.substring(openIdResponse.indexOf("{"), openIdResponse.lastIndexOf("}") + 1);
        String openId = objectMapper.readTree(openIdJson).path("openid").asText();
        if (openId.isBlank()) {
            throw new BusinessException(401, "获取 QQ OpenID 失败");
        }

        // 3. 获取 QQ 用户信息 (昵称、头像)
        String userUrl = "https://graph.qq.com/user/get_user_info?access_token=" + accessToken +
                "&oauth_consumer_key=" + clientId + "&openid=" + openId;
        JsonNode userInfo = objectMapper.readTree(restTemplate.getForObject(userUrl, String.class));
        String nickname = userInfo.path("nickname").asText("qq_" + openId.substring(0, Math.min(6, openId.length())));
        String avatarUrl = userInfo.path("figureurl_qq_2").asText("");

        String clientIp = resolveClientIp();

        // 4. 查询或自动注册本地账号（事务保障用户与角色原子写入）
        User user = userService.getOne(new LambdaQueryWrapper<User>().eq(User::getUsername, openId));
        if (user == null) {
            user = new User();
            user.setUsername(openId);
            user.setNickname(nickname);
            user.setLoginType(2);
            user.setStatus(1);
            // 使用高熵随机串做 BCrypt 哈希，杜绝第三方账号被弱密码 "123456" 接管
            String unguessablePwd = UUID.randomUUID().toString() + UUID.randomUUID();
            user.setPassword(BCrypt.hashpw(unguessablePwd, BCrypt.gensalt()));
            user.setAvatar(avatarUrl);
            user.setLoginIp(clientIp);
            user.setLastLoginTime(LocalDateTime.now());
            userService.save(user);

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

        StpUtil.login(user.getId());
        return new RespLoginVO(
                StpUtil.getTokenValue(),
                openId,
                user.getNickname(),
                user.getAvatar(),
                user.getEmail() != null ? user.getEmail() : "",
                user.getPhone() != null ? user.getPhone() : ""
        );
    }

    private String resolveClientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "127.0.0.1" : IpUtils.getIpAddress(attributes.getRequest());
    }
}

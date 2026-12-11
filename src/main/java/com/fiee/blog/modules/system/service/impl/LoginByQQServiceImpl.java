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

    private static final String PROVIDER_QQ = "qq";

    private final UserService userService;
    private final UserRoleService userRoleService;
    private final RoleService roleService;
    private final UserOauthMapper userOauthMapper;
    private final RedisUtils redisUtils;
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
                                UserOauthMapper userOauthMapper,
                                RedisUtils redisUtils,
                                RestTemplate restTemplate,
                                ObjectMapper objectMapper) {
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.roleService = roleService;
        this.userOauthMapper = userOauthMapper;
        this.redisUtils = redisUtils;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public RespLoginVO qqLogin(Map<String, String> param) throws Exception {
        String code = param != null ? param.get("code") : null;
        if (code == null || code.isBlank()) {
            throw new BusinessException(400, "QQ 授权码(code)不能为空");
        }
        // 若前端携带了由 /api/v1/public/auth/state 签发的 state，则在 Redis 中原子校验并一次性消费（防 CSRF 与手机端跨 Tab 丢 state）
        String state = param.get("state");
        if (state != null && !state.isBlank()) {
            Boolean valid = redisUtils.delete(CommonConstants.Redis.OAUTH_STATE_PREFIX + state.trim());
            if (!Boolean.TRUE.equals(valid)) {
                throw new BusinessException(400, "登录授权状态已失效或无效，请重新发起 QQ 登录");
            }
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

        // 4. 优先通过 tb_user_oauth 绑定表定位用户（彻底解耦 openId 与 username）
        User user = findUserByOauthOrLegacy(openId);
        if (user == null) {
            user = new User();
            // 生成简短好记的默认用户名（不再把 32 位 openId 塞进 username）
            user.setUsername(generateUniqueQqUsername());
            user.setNickname(nickname);
            user.setLoginType(2);
            user.setStatus(1);
            // 标记尚未设置本地密码，引导用户在个人中心按需设置登录账号/密码
            user.setHasPassword(0);
            String unguessablePwd = UUID.randomUUID().toString() + UUID.randomUUID();
            user.setPassword(BCrypt.hashpw(unguessablePwd, BCrypt.gensalt()));
            user.setAvatar(avatarUrl);
            user.setLoginIp(clientIp);
            user.setLastLoginTime(LocalDateTime.now());
            userService.save(user);

            // 写入第三方绑定关系
            saveOauthBinding(user.getId(), openId);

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
    }

    /**
     * 先查 tb_user_oauth；若未命中再兼容历史老数据（username == openId），命中则自动补录绑定关系
     */
    private User findUserByOauthOrLegacy(String openId) {
        UserOauth oauth = userOauthMapper.selectOne(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getProvider, PROVIDER_QQ)
                .eq(UserOauth::getProviderUserId, openId)
                .last("LIMIT 1"));
        if (oauth != null) {
            User boundUser = userService.getOne(new LambdaQueryWrapper<User>()
                    .eq(User::getId, oauth.getUserId())
                    .eq(User::getIsDeleted, 0));
            if (boundUser != null) {
                return boundUser;
            }
        }
        // 兼容老账号兜底
        User legacyUser = userService.getOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, openId)
                .eq(User::getIsDeleted, 0));
        if (legacyUser != null) {
            saveOauthBinding(legacyUser.getId(), openId);
            return legacyUser;
        }
        return null;
    }

    private void saveOauthBinding(Long userId, String openId) {
        UserOauth binding = new UserOauth();
        binding.setUserId(userId);
        binding.setProvider(PROVIDER_QQ);
        binding.setProviderUserId(openId);
        binding.setCreateTime(LocalDateTime.now());
        try {
            userOauthMapper.insert(binding);
        } catch (DuplicateKeyException ignored) {
            // 并发幂等兜底
        }
    }

    private String generateUniqueQqUsername() {
        for (int i = 0; i < 8; i++) {
            String candidate = "qq_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
            long exists = userService.count(new LambdaQueryWrapper<User>().eq(User::getUsername, candidate));
            if (exists == 0) {
                return candidate;
            }
        }
        return "qq_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String resolveClientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? "127.0.0.1" : IpUtils.getIpAddress(attributes.getRequest());
    }
}

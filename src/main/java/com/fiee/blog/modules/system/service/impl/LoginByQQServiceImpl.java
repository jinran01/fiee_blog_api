package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.service.RoleService;
import com.fiee.blog.modules.system.service.UserRoleService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.IpUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Map;


@Service
public class LoginByQQServiceImpl {
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RoleService roleService;

    @Value("${oauth.qq.client-id}")
    private String clientId;

    @Value("${oauth.qq.client-secret}")
    private String clientSecret;

    @Value("${oauth.qq.redirect-uri}")
    private String redirectUri;

    public LoginByQQServiceImpl(UserService userService, UserRoleService userRoleService, RoleService roleService) {
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.roleService = roleService;
    }

    public RespLoginVO qqLogin(Map<String, String> param) throws Exception {
        String code = param.get("code");
        // 1. 获取 Access Token
        String tokenUrl = "https://graph.qq.com/oauth2.0/token?grant_type=authorization_code&client_id=" + clientId + 
                          "&client_secret=" + clientSecret + "&code=" + code + "&redirect_uri=" + redirectUri;
        String tokenResponse = restTemplate.getForObject(tokenUrl, String.class);
        String accessToken = tokenResponse.split("&")[0].split("=")[1];

        // 2. 获取 OpenID (QQ 唯一标识)
        String openIdUrl = "https://graph.qq.com/oauth2.0/me?access_token=" + accessToken;
        String openIdResponse = restTemplate.getForObject(openIdUrl, String.class);
        String openIdJson = openIdResponse.substring(openIdResponse.indexOf("{"), openIdResponse.lastIndexOf("}") + 1);
        String openId = objectMapper.readTree(openIdJson).get("openid").asText();

        // 3. 获取 QQ 用户信息 (昵称、头像)
        String userUrl = "https://graph.qq.com/user/get_user_info?access_token=" + accessToken + 
                         "&oauth_consumer_key=" + clientId + "&openid=" + openId;
        JsonNode userInfo = objectMapper.readTree(restTemplate.getForObject(userUrl, String.class));
        String nickname = userInfo.get("nickname").asText();
        String avatarUrl = userInfo.get("figureurl_qq_2").asText();

        // 4. 业务逻辑：查询或注册用户 (复用原有逻辑)
        User one = userService.getOne(new LambdaQueryWrapper<User>().eq(User::getUsername, "qq_" + openId));
        if (one == null) {
            User user = new User();
            // 🎯 核心：生成诸如 "wx_7a9d2c4b" 或 "blog_17923415" 这样的优雅用户名
//            String randomSuffix = UUID.randomUUID().toString().replaceAll("-", "").substring(0, 8);
//            user.setUsername("wx_" + randomSuffix);
            //TODO优化通过qq登录时注册所生成的username
            user.setUsername("qq_" + openId);
            user.setNickname(nickname);
            user.setLoginType(2);
            user.setPassword(BCrypt.hashpw("123456", BCrypt.gensalt()));
            user.setAvatar(avatarUrl);
            //从当前线程上下文中获取全局 Request 对象
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            //更新时间和登录ip
            if (attributes == null) {
                user.setLoginIp("127.0.0.1");
            }else {
                user.setLoginIp(IpUtils.getIpAddress(attributes.getRequest()));
            }
            userService.save(user);
            // 获取user角色id
            Role role = roleService.getOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "user"));
            UserRole userRole = new UserRole();
            userRole.setUserId(user.getId());
            userRole.setRoleId(role.getId());
            userRoleService.save(userRole);
            StpUtil.login(user.getId());
            return new RespLoginVO(StpUtil.getTokenValue(), "qq_" + openId, nickname, avatarUrl,user.getEmail()!=null?user.getEmail():"", user.getPhone()!=null?user.getPhone():"");
        } else {
            if (one.getStatus() == 0) {
                throw new RuntimeException("该账号已被禁用，请联系管理员");
            }

            StpUtil.login(one.getId());
            //从当前线程上下文中获取全局 Request 对象
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            //更新时间和登录ip
            if (attributes == null) {
                one.setLoginIp("127.0.0.1");
            }else {
                one.setLoginIp(IpUtils.getIpAddress(attributes.getRequest()));
            }
            one.setLastLoginTime(LocalDateTime.now());
            userService.updateById(one);
            return new RespLoginVO(StpUtil.getTokenValue(), "qq_" + openId, one.getNickname(), one.getAvatar(),one.getEmail()!=null?one.getEmail():"", one.getPhone()!=null?one.getPhone():"");
        }
    }
}
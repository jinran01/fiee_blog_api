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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class LoginByGithubServiceImpl {
    @Autowired
    private RoleService roleService;
    private final UserService userService;
    private final UserRoleService userRoleService;

    @Value("${oauth.github.client-id}")
    private String clientId;

    @Value("${oauth.github.client-secret}")
    private String clientSecret;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LoginByGithubServiceImpl(UserService userService, UserRoleService userRoleService) {
        this.userService = userService;
        this.userRoleService = userRoleService;
    }

    public RespLoginVO githubLogin(Map<String, String> param) {
        String code = param.get("code");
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

            ResponseEntity<String> response = restTemplate.postForEntity(tokenUrl, new HttpEntity<>(tokenParams, headers), String.class);
            JsonNode tokenJson = objectMapper.readTree(response.getBody());
            String accessToken = tokenJson.get("access_token").asText();

            // B. 用 access_token 换取用户开放资源
            String userUrl = "https://api.github.com/user";
            HttpHeaders userHeaders = new HttpHeaders();
            userHeaders.setBearerAuth(accessToken);

            ResponseEntity<String> userResponse = restTemplate.exchange(userUrl, HttpMethod.GET, new HttpEntity<>(userHeaders), String.class);
            JsonNode userJson = objectMapper.readTree(userResponse.getBody());

            String githubId = userJson.get("id").asText();
            String nickname = userJson.get("login").asText();
            String avatarUrl = userJson.get("avatar_url").asText();

            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(User::getUsername,githubId);
            User one = userService.getOne(wrapper);
            if (one==null) {
                //新建用户
                User user = new User();
                user.setUsername(githubId);
                user.setNickname(nickname);
                user.setAvatar(avatarUrl);
                user.setLoginType(3);
                user.setPassword(BCrypt.hashpw("123456", BCrypt.gensalt()));
                //从当前线程上下文中获取全局 Request 对象
                ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                //更新时间和登录ip
                if (attributes == null) {
                    user.setLoginIp("127.0.0.1");
                }else {
                    user.setLoginIp(IpUtils.getIpAddress(attributes.getRequest()));
                }
                userService.save(user);
                //给新建用户分配角色
                // 获取user角色id
                Role role = roleService.getOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "user"));
                UserRole  userRole = new UserRole();
                userRole.setUserId(user.getId());
                userRole.setRoleId(role.getId());
                userRoleService.save(userRole);
                StpUtil.login(user.getId());
            }
            if (one != null) {
                if (one.getStatus() == 0) {
                    throw new BusinessException(403,"该账号已被禁用，请联系管理员");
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
            }

            // D. 组装结果返还 Nuxt 前端[cite: 1, 2]
            RespLoginVO vo = new RespLoginVO(StpUtil.getTokenValue(),githubId,nickname,avatarUrl,one.getEmail()!=null?one.getEmail():"",one.getPhone()!=null?one.getPhone():"");
            return vo;
        } catch (Exception e) {
            return null;
        }
    }

}

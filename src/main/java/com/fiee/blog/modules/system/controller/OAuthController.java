package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.service.impl.LoginByGithubServiceImpl;
import com.fiee.blog.modules.system.service.impl.LoginByQQServiceImpl;
import com.fiee.blog.utils.RedisUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Tag(name = "第三方OAuth登录", description = "提供 OAuth state 签发及 QQ/GitHub 回调登录")
@RestController
@RequestMapping("/api/v1/public/auth")
public class OAuthController {

    @Autowired
    private LoginByGithubServiceImpl loginByGithubServiceImpl;

    @Autowired
    private LoginByQQServiceImpl loginByQQServiceImpl;

    @Autowired
    private RedisUtils redisUtils;

    /**
     * 签发一次性 OAuth 防 CSRF state（存入 Redis，5 分钟有效）
     * 解决手机端唤起 QQ App 授权后回调新开 Tab / 跨浏览器容器导致 sessionStorage 丢失 state 的问题
     */
    @AccessLimit(maxCount = 20, seconds = 60)
    @Operation(summary = "获取第三方登录防CSRF state", description = "签发一次性随机 state 存入 Redis（5分钟有效），回调时随 code 一并提交给后端校验")
    @GetMapping("/state")
    public Result<Map<String, String>> generateOAuthState() {
        String state = UUID.randomUUID().toString().replace("-", "");
        redisUtils.set(CommonConstants.Redis.OAUTH_STATE_PREFIX + state, "1", 5, TimeUnit.MINUTES);
        return Result.success(Collections.singletonMap("state", state));
    }

    @AccessLimit(maxCount = 3, seconds = 60)
    @Log(value = "第三方github登录")
    @Operation(summary = "第三方Github登录")
    @PostMapping("/github")
    public Result<RespLoginVO> githubLoginCallback(@RequestBody Map<String, String> param) {
        return Result.success(loginByGithubServiceImpl.githubLogin(param));
    }

    @AccessLimit(maxCount = 3, seconds = 60)
    @Log(value = "第三方qq登录")
    @Operation(summary = "第三方QQ登录")
    @PostMapping("/qq")
    public Result<RespLoginVO> qqLoginCallback(@RequestBody Map<String, String> param) throws Exception {
        return Result.success(loginByQQServiceImpl.qqLogin(param));
    }
}

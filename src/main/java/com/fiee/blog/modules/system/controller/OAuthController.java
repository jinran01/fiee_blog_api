package com.fiee.blog.modules.system.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.service.impl.LoginByGithubServiceImpl;
import com.fiee.blog.modules.system.service.impl.LoginByQQServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/public/auth")
public class OAuthController {
    @Autowired
    LoginByGithubServiceImpl loginByGithubServiceImpl;
    @Autowired
    LoginByQQServiceImpl loginByQQServiceImpl;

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

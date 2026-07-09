package com.fiee.blog.modules.article.controller;


import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.dto.UserUpdateDto;
import com.fiee.blog.modules.system.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class UserProfileController {

    @Autowired
    private UserService userService;

    /**
     * 🛰️ 终结点 ①：发送邮箱验证码 (放行在 public 公共白名单)
     */
    @AccessLimit(maxCount = 1,seconds = 60)
    @Log(value = "获取邮箱验证码")
    @Operation(summary = "获取邮箱验证码")
    @GetMapping("/public/email/code")
    public Result<Boolean> sendEmailCode(@RequestParam String email) {
        return Result.success(userService.sendEmailCode(email));
    }

    /**
     * 🛰️ 终结点 ②：保存/覆写用户个人资料
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Operation(summary = "更改前台用户个人资料")
    @Log(value = "前台更改用户个人资料")
    @PostMapping("/user/update")
    public Result<Boolean> updateProfile(@RequestBody UserUpdateDto userUpdateDto) {
        return Result.success(userService.updateUserProfile(userUpdateDto));
    }
}
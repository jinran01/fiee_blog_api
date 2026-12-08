package com.fiee.blog.modules.system.controller;


import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.dto.*;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.model.vo.UserProfileVO;
import com.fiee.blog.modules.system.model.vo.UserVO;
import com.fiee.blog.modules.system.param.UserQueryParam;
import com.fiee.blog.modules.system.param.UserResetPasswordDTO;
import com.fiee.blog.modules.system.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Tag(name="用户管理")
@RestController
@RequestMapping("/api/v1/sys")
public class UserController {

    @Autowired()
    private UserService userService;
    /**
     * 用户登录接口 (之前在 SaTokenConfig 中已配置放行)
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Operation(summary = "用户登录")
    @Parameter
    @Log(value = "登录操作")
    @PostMapping("/login")
    public Result<RespLoginVO> login(@RequestBody ReqLoginDTO loginDTO) {
        // 参数简单校验
        if (loginDTO.username() == null || loginDTO.username().isBlank()) {
            return Result.fail("用户名不能为空");
        }
        if (loginDTO.password() == null || loginDTO.password().isBlank()) {
            return Result.fail("密码不能为空");
        }
        // 调用业务层执行核心登录
        RespLoginVO loginVO = userService.login(loginDTO);
        return Result.success(loginVO);
    }

    @Log(value = "注册用户")
    @AccessLimit(seconds = 60, maxCount = 1)
    @PostMapping("/register")
    public Result<Boolean> register(@Validated @RequestBody RegisterDTO registerDTO) {
        boolean success = userService.register(registerDTO);
        return Result.success(success);
    }
    /**
     * 1. 分页条件查询用户列表
     * 前端对应: fetchData()
     */
    @Operation(summary = "获取用户列表")
    @Parameter
    @GetMapping("/user/list")
    public Result<IPage<UserVO>> getUserList(UserQueryParam param) {
        IPage<UserVO> userPage = userService.getUserPage(param);
        return Result.success(userPage);
    }

    @Operation(summary = "获取当前登录用户的详细个人资料", description = "通过 Sa-Token 自动获取当前会话用户，多表联查其角色名称")
    @GetMapping("/user/profile")
    public Result<UserProfileVO> getUserProfile() {
        return Result.success(userService.getUserProfile());
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("更新个人基本资料")
    @Operation(summary = "更新当前登录用户的个人基本资料", description = "更新成功后，前端将同步本地 localStorage 缓存")
    @PostMapping("/user/profile/update")
    public Result<Void> updateProfile(@Validated @RequestBody UpdateProfileDTO profileDTO) {
        userService.updateProfile(profileDTO);
        return Result.success();
    }
    /**
     * 修改个人安全密码
     * 前端对应: 个人资料修改密码
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("修改个人安全密码")
    @Operation(summary = "修改当前登录用户的安全密码", description = "修改成功后，为了账户安全，Sa-Token 会强制注销其当前的全部登录会话")
    @PostMapping("/user/profile/password")
    public Result<Void> updatePassword(@Validated @RequestBody UpdatePasswordDTO passwordDTO) {
        userService.updatePassword(passwordDTO);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("发送个人中心换绑邮箱验证码")
    @Operation(summary = "发送换绑邮箱验证码", description = "校验邮箱格式与唯一性，60秒防刷限制，发送6位数字验证码（5分钟有效）")
    @PostMapping("/user/profile/email/code")
    public Result<Void> sendProfileEmailCode(@Validated @RequestBody ProfileEmailCodeDTO dto) {
        userService.sendProfileEmailCode(dto);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 5)
    @Log("验证并更换个人密保邮箱")
    @Operation(summary = "验证并更新邮箱", description = "核对 Redis 验证码，通过后更新当前登录用户邮箱并删除验证码")
    @PostMapping("/user/profile/email")
    public Result<Void> bindProfileEmail(@Validated @RequestBody ProfileEmailBindDTO dto) {
        userService.bindProfileEmail(dto);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 5)
    @Log("第三方用户首次设置本地登录凭证")
    @Operation(summary = "第三方用户首次设置登录账号与初始密码", description = "仅限 hasPassword=false 的第三方快捷登录用户免原密码设置本地登录凭证")
    @PostMapping("/user/profile/credentials")
    public Result<Void> setupInitialCredentials(@Validated @RequestBody SetupCredentialsDTO dto) {
        userService.setupInitialCredentials(dto);
        return Result.success();
    }
    /**
     * 2. 新增用户
     * 前端对应: submitForm() (没有 formData.id 的情况)
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("新增/编辑用户")
    @Operation(summary = "新增/编辑用户", description = "新增/编辑用户")
    @PostMapping("/user/update")
    public Result<Void> addUser(@RequestBody UserDTO userDTO) {
        userService.saveOrUpdateUser(userDTO);
        return Result.success();
    }

//    /**
//     * 3. 修改用户信息
//     * 前端对应: submitForm() (有 formData.id 的情况)
//     */
//    @PutMapping
//    public Result<Void> updateUser(@RequestBody UserDTO userDTO) {
//        userService.(userDTO);
//        return Result.success();
//    }

    /**
     * 4. 更新账号状态 (启用/禁用)
     * 前端对应: handleStatusChange()
     */
    @Log("更新账号状态 (启用/禁用)")
    @AccessLimit(seconds = 60, maxCount = 10)
    @Operation(summary = "后台更新用户状态", description = "后台更新用户状态")
    @PutMapping("/user/{id}/status/{status}")
    public Result<Void> updateStatus(@PathVariable Long id, @PathVariable Integer status) {
        userService.changeUserStatus(id, status);
        return Result.success();
    }

    /**
     * 5. 重置密码
     * 前端对应: handleResetPwd()
     */
    /**
     * 🎯 新增：管理员强制重置用户密码接口
     * 完美对应前端 `resetUserPasswordAPI`
     */
    @AccessLimit(seconds = 60, maxCount = 10)
    @Log("强行重置用户密码")
    @Operation(summary = "强行重置用户密码", description = "由管理员调用，重置用户密码后会安全踢下线使其登录凭证即时失效")
    @PutMapping("/user/password/reset")
    public Result<Void> resetPassword(@Validated @RequestBody UserResetPasswordDTO resetDTO) {
        userService.resetPassword(resetDTO);
        return Result.success();
    }

    /**
     * 6. 删除用户
     * 前端对应: handleDelete()
     */
    @AccessLimit(seconds = 60, maxCount = 10)
    @Log("删除用户")
    @DeleteMapping("/user/{id}")
    public Result<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 20)
    @Log("强制下线用户")
    @Operation(summary = "管理员强制踢出指定用户在线会话", description = "立即注销目标用户全端 Sa-Token 会话，禁止对自己或超级管理员执行")
    @PostMapping("/user/{id}/kickout")
    public Result<Boolean> kickoutUser(@PathVariable Long id) {
        userService.kickoutUser(id);
        return Result.success(true);
    }



    /**
     * 登出
     * @return
     */
    @Log("用户登出")
    @Operation(summary = "用户登出")
    @PostMapping("/logout")
    public Result<Void> logout() {
        // 一行代码注销登录
        StpUtil.logout();
        return Result.success();
    }
}

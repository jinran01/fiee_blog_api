package com.fiee.blog.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.fiee.blog.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常拦截器
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ======================== Sa-Token 核心异常拦截 ========================

    /**
     * 拦截：未登录异常
     */
    @ExceptionHandler(NotLoginException.class)
    public Result<Void> handleNotLoginException(NotLoginException e) {
        log.warn("用户未登录或Token失效: {}", e.getMessage());
        return Result.fail(401, "您尚未登录或会话已过期，请重新登录");
    }

    /**
     * 拦截：缺少角色异常
     */
    @ExceptionHandler(NotRoleException.class)
    public Result<Void> handleNotRoleException(NotRoleException e) {
        return Result.fail(403, "权限不足：您没有访问该资源的管理员角色");
    }

    /**
     * 拦截：缺少权限(URI)异常
     */
    @ExceptionHandler(NotPermissionException.class)
    public Result<Void> handleNotPermissionException(NotPermissionException e) {
        return Result.fail(403, "权限不足：您无权执行此操作");
    }

    // ======================== 业务与参数异常拦截 ========================

    /**
     * 拦截：自定义业务异常（准确透传业务状态码如 400/401/403/404/429 及友好提示）
     */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        int code = e.getCode() != null ? e.getCode() : 500;
        log.warn("业务校验拦截 [code={}]: {}", code, e.getMessage());
        return Result.fail(code, e.getMessage());
    }

    /**
     * 拦截：参数校验异常 (如 IllegalArgumentException)
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public Result<Void> handleIllegalArgumentException(IllegalArgumentException e) {
        log.warn("参数校验失败: {}", e.getMessage());
        return Result.fail(400, e.getMessage());
    }

    /**
     * 拦截：DTO 参数校验不通过抛出的异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidationException(MethodArgumentNotValidException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String defaultMessage = fieldError != null ? fieldError.getDefaultMessage() : "参数校验失败";
        return Result.fail(400, defaultMessage);
    }

    // ======================== 未知系统异常兜底 ========================

    /**
     * 兜底拦截：所有未预期的异常（包括 SQL、Redis、NPE 等 RuntimeException）
     * 严禁向前端透传 e.getMessage()，防止泄露内部表结构或堆栈敏感信息
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统未知内部异常: ", e);
        return Result.fail(500, "系统繁忙，请稍后再试");
    }
}

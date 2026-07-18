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
        // 建议向前端返回 401 状态码，前端拦截器识别到 401 会自动跳转到登录页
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

    // ======================== 业务与系统异常拦截 ========================

    /**
     * 拦截：自定义业务异常 (处理我们在 Service 中手动 throw new RuntimeException("...") 的情况)
     */
    @ExceptionHandler(RuntimeException.class)
    public Result<Void> handleRuntimeException(RuntimeException e) {
        log.error("业务逻辑异常: {}", e.getMessage(), e); // 打印完整堆栈方便后端排查
        return Result.fail(500, e.getMessage()); // 将我们在代码里写的错误提示直接返回给前端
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
     * 兜底拦截：所有未知的 Exception (防止系统崩溃白屏)
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统未知内部异常: ", e);
        // 生产环境千万不要把 e.getMessage() 直接返回给前端，可能会暴露 SQL 报错等敏感信息
        return Result.fail(500, "系统繁忙，请稍后再试");
    }
    /**
     * 🎯 拦截 DTO 参数校验不通过抛出的异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidationException(MethodArgumentNotValidException e) {
        // 1. 拿到所有的错误字段，并提取你在 DTO 上写的 message 自定义提示
        FieldError fieldError = e.getBindingResult().getFieldError();
        String defaultMessage = "参数校验失败";

        if (fieldError != null) {
            // 拿到你在 DTO 上写的 "用户名长度必须在 4-20 位之间"
            defaultMessage = fieldError.getDefaultMessage();
        }

        // 2. 包装成你项目统一的失败返回体（假设你的统一返回体是 Result，状态码 400）
        return Result.fail(400, defaultMessage);
    }
}

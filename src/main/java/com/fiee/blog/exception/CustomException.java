package com.fiee.blog.exception;

import lombok.Getter;

/**
 * 企业级通用业务自定义异常
 */
@Getter // 🎯 方便全局异常处理器获取里面的 code 和 message
public class CustomException extends RuntimeException {
    
    private final Integer code;
    private final String message;

    // 构造函数 A：只传错误信息（默认给 500 状态码）
    public CustomException(String message) {
        super(message);
        this.code = 500;
        this.message = message;
    }

    // 构造函数 B：自定义状态码和错误信息（最常用）
    public CustomException(Integer code, String message) {
        super(message);
        this.code = code;
        this.message = message;
    }
}
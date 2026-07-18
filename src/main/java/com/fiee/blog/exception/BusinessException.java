package com.fiee.blog.exception;

import lombok.Getter;

/**
 * 🎯 自定义业务异常，用于封装业务逻辑错误
 */
@Getter // 方便全局异常处理器获取 code 和 message
public class BusinessException extends RuntimeException {

    private final Integer code;
    private final String message;

    /**
     * 默认错误码 500
     */
    public BusinessException(String message) {
        super(message);
        this.code = 500;
        this.message = message;
    }

    /**
     * 自定义错误码和错误信息
     */
    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
        this.message = message;
    }
}
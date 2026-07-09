package com.fiee.blog.common.result;

import lombok.Data;

@Data
public class Result<T> {

    /**
     * 业务状态码 (例如：200-成功，500-系统异常，401-未登录，403-无权限)
     */
    private Integer code;

    /**
     * 提示信息 (给前端展示用的)
     */
    private String message;

    /**
     * 核心响应数据 (泛型，可以是对象、集合或 null)
     */
    private T data;

    // --- 构造方法私有化，强制使用静态工厂方法 ---
    private Result() {}

    // --- 成功响应枚举 ---
    public static <T> Result<T> success() {
        return success(null);
    }

    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage("操作成功");
        result.setData(data);
        return result;
    }

    // --- 失败响应枚举 ---
    public static <T> Result<T> fail(Integer code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        result.setData(null);
        return result;
    }

    public static <T> Result<T> fail(String message) {
        // 默认业务异常状态码设为 500
        return fail(500, message);
    }
}
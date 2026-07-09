package com.fiee.blog.common.annotation;

import java.lang.annotation.*;

/**
 * 自定义操作日志注解
 * 可以标记在 Controller 的类或方法上，用于 AOP 拦截并记录系统日志
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Log {
    
    /**
     * 模块名称或操作描述 (例如: "分页获取用户列表", "修改用户状态")
     */
    String value() default "";
    
    /**
     * 是否保存请求的响应结果 (若返回数据量过大，可设为 false 避免日志膨胀)
     */
    boolean saveResponse() default true;
}
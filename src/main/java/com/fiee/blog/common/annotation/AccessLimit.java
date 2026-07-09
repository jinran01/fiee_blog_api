package com.fiee.blog.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 📡 极客安全：接口高频防刷/限流阻尼自定义注解
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AccessLimit {

    /**
     * ⏳ 锁定周期时间跨度 (单位：秒)
     */
    int seconds() default 5;

    /**
     * 📊 周期内允许的最大发射载波频次
     */
    int maxCount() default 5;

    /**
     * 🔒 审计拦截提示信息
     */
    String message() default "⚠️ 访问过于频繁：您的请求速率已触发数据中枢熔断保护，请稍后再试。";
}
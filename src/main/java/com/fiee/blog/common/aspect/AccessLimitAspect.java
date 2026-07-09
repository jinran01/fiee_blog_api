package com.fiee.blog.common.aspect;


import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.exception.BizException; // 导入你项目的自定义业务异常类
import com.fiee.blog.utils.RedisUtils; // 🎯 完美咬合你的 Redis 工具类
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AccessLimitAspect {

    private final RedisUtils redisUtils; //

    private static final String REDIS_LIMIT_PREFIX = "blog:access_limit:";

    @Before("@annotation(accessLimit)")
    public void doAccessLimitIntercept(JoinPoint joinPoint, AccessLimit accessLimit) {
        // 1. 获取当前外部网络信道的请求上下文
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) return;
        HttpServletRequest request = attributes.getRequest();

        // 2. 提取访客物理特征标识：IP 节点 + 访问端点 URI
        String ip = getClientIp(request);
        String uri = request.getRequestURI();
        
        // 组装 Redis 排他自增键槽
        String redisKey = REDIS_LIMIT_PREFIX + uri + ":" + ip;

        int seconds = accessLimit.seconds();
        int maxCount = accessLimit.maxCount();

        // 3. 🎯 原子计数审计：调用你封装的 redisUtils.incr 方法自增 1
        Long currentCount = redisUtils.incr(redisKey, 1);

        if (currentCount != null && currentCount == 1) {
            // 🌟 首次发射：为当前 IP 的时间线窗口注入生存冷却周期 TTL
            redisUtils.expire(redisKey, seconds, TimeUnit.SECONDS);
        }

        // 4. 超频阻尼熔断判定
        if (currentCount != null && currentCount > maxCount) {
            log.warn("🚨 [安全防刷拦截器]：检测到恶意冲刷行为！恶意源 IP: [{}], 企图高频轰炸接口: [{}], 周期内触发频次: [{}/{}]", 
                    ip, uri, currentCount, maxCount);
            
            // 💥 直接抛出自定义异常，由你的全局异常处理器 GlobalExceptionHandler 捕获返还给 Nuxt/Vue 前端
            throw new RuntimeException(accessLimit.message());
        }
    }

    /**
     * 辅助工具：高保真脱水解析访客真实的物理外网 IP
     */
    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("x-forwarded-for");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // 处理多级代理转发产生的多个 IP 链
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return "0:0:0:0:0:0:0:1".equals(ip) ? "127.0.0.1" : ip;
    }
}
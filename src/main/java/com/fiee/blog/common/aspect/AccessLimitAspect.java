package com.fiee.blog.common.aspect;

import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.utils.IpUtils;
import com.fiee.blog.utils.RedisUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;

/**
 * 接口防刷限流切面（基于 Redis Lua 脚本的固定窗口原子计数器）
 * 相比先 INCR 再 EXPIRE 的两步写法，Lua 脚本在 Redis 单线程内原子执行，
 * 彻底杜绝两步之间网络抖动/宕机导致 Key 永不过期（IP 被永久封禁）的风险。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AccessLimitAspect {

    private static final String REDIS_LIMIT_PREFIX = "blog:access_limit:";

    /**
     * 原子限流 Lua 脚本：
     * 1. 对 KEYS[1] 执行 INCR 自增计数
     * 2. 若是窗口内首次请求（count == 1），或异常遗留了无 TTL 的永久 Key（TTL == -1），则设置过期时间 ARGV[1]（秒）
     * 3. 返回当前窗口内累计请求次数
     */
    private static final DefaultRedisScript<Long> ACCESS_LIMIT_SCRIPT;

    static {
        ACCESS_LIMIT_SCRIPT = new DefaultRedisScript<>();
        ACCESS_LIMIT_SCRIPT.setResultType(Long.class);
        ACCESS_LIMIT_SCRIPT.setScriptText(
                "local count = redis.call('INCR', KEYS[1]) " +
                "if count == 1 or redis.call('TTL', KEYS[1]) == -1 then " +
                "    redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) " +
                "end " +
                "return count"
        );
    }

    private final RedisUtils redisUtils;

    @Before("@annotation(accessLimit)")
    public void doAccessLimitIntercept(JoinPoint joinPoint, AccessLimit accessLimit) {
        // 1. 获取当前 HTTP 请求上下文
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return;
        }
        HttpServletRequest request = attributes.getRequest();

        // 2. 统一复用 IpUtils 解析客户端 IP，并拼接接口 URI 作为限流维度
        String ip = IpUtils.getIpAddress(request);
        String uri = request.getRequestURI();
        String redisKey = REDIS_LIMIT_PREFIX + uri + ":" + ip;

        int seconds = accessLimit.seconds();
        int maxCount = accessLimit.maxCount();

        // 3. 单次 Lua 脚本原子完成“计数自增 + TTL 兜底设置”
        Long currentCount = redisUtils.executeLua(
                ACCESS_LIMIT_SCRIPT,
                Collections.singletonList(redisKey),
                String.valueOf(seconds)
        );

        // 4. 超过窗口阈值则直接熔断拦截
        if (currentCount != null && currentCount > maxCount) {
            log.warn("🚨 [安全防刷拦截器]：检测到高频访问！源 IP: [{}], 接口: [{}], 周期内次数: [{}/{}]",
                    ip, uri, currentCount, maxCount);
            throw new BusinessException(429, accessLimit.message());
        }
    }
}

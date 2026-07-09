package com.fiee.blog.common.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.modules.system.entity.SysLog;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.SysLogService;
import com.fiee.blog.modules.system.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统统一日志切面
 * 拦截所有标注了 @Log 注解的方法，采集审计元数据，并异步落库。
 * 内置敏感信息自动脱敏脱密过滤机制。
 */
@Aspect
@Component
@Slf4j
public class LogAspect {

    private final ObjectMapper objectMapper;
    private final SysLogService sysLogService;
    private final UserService userService;

    // 注入依赖
    public LogAspect(ObjectMapper objectMapper, SysLogService sysLogService, UserService userService) {
        this.objectMapper = objectMapper;
        this.sysLogService = sysLogService;
        this.userService = userService;
    }

    /**
     * 环绕通知：拦截标记了 @Log 注解的方法
     */
    @Around("@annotation(logAnnotation)")
    public Object doAround(ProceedingJoinPoint joinPoint, Log logAnnotation) throws Throwable {
        long startTime = System.currentTimeMillis();

        // 1. 获取当前请求的 Request 属性
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attributes != null ? attributes.getRequest() : null;

        // 2. 解析被拦截方法的信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String className = joinPoint.getTarget().getClass().getName();
        String methodName = method.getName();

        // 3. 初始化并填充日志对象的基础信息
        SysLog sysLog = new SysLog();
        sysLog.setIp(request != null ? getIpAddr(request) : "未知IP");
        sysLog.setUrl(request != null ? request.getRequestURI() : "未知URL");
        sysLog.setHttpMethod(request != null ? request.getMethod() : "未知Method");
        sysLog.setOperation(logAnnotation.value());
        sysLog.setMethod(className + "." + methodName + "()");
        sysLog.setCreateTime(LocalDateTime.now());

        // 4. 获取当前 Sa-Token 登录的用户信息
        String operator = "未登录游客";
        try {
            if (StpUtil.isLogin()) {
                String id = StpUtil.getLoginIdAsString();
                User user = userService.getById(id);
                operator =  user.getUsername();
            }
        } catch (Exception e) {
            log.warn("读取操作人信息失败: {}", e.getMessage());
        }
        sysLog.setOperator(operator);

        // 5. 序列化请求参数并进行敏感信息脱敏
        String params = "";
        try {
            Object[] args = joinPoint.getArgs();
            List<Object> logArgs = new ArrayList<>();
            for (Object arg : args) {
                if (arg instanceof HttpServletRequest || arg instanceof HttpServletResponse || arg instanceof MultipartFile) {
                    continue;
                }
                logArgs.add(arg);
            }
            params = objectMapper.writeValueAsString(logArgs);
            // 🎯 对请求参数进行敏感数据过滤
            params = maskSensitiveData(params);
        } catch (Exception e) {
            params = "[参数序列化失败]";
        }
        sysLog.setParams(params);

        // 打印请求日志
//        log.info("[API Request] 操作人: {} | 操作内容: {} | 请求IP: {} | 请求方式: {} | 请求路径: {} | 参数: {}",
//                operator, sysLog.getOperation(), sysLog.getIp(), sysLog.getHttpMethod(), sysLog.getUrl(), params);

        Object result;
        try {
            // 执行目标方法
            result = joinPoint.proceed();
            sysLog.setStatus(1); // 成功状态标记
        } catch (Throwable throwable) {
            // 异常捕获落库
            long costTime = System.currentTimeMillis() - startTime;
            sysLog.setStatus(0); // 失败状态标记
            sysLog.setCostTime(costTime);
            sysLog.setExceptionInfo(throwable.getMessage());

            // 异步保存错误日志
            sysLogService.saveLogAsync(sysLog);

            log.error("[API Exception] 操作内容: {} | 请求路径: {} | 耗时: {}ms | 异常信息: {}",
                    sysLog.getOperation(), sysLog.getUrl(), costTime, throwable.getMessage(), throwable);
            throw throwable;
        }

        // 6. 计算耗时并记录响应（同时对返回结果进行敏感信息脱敏）
        long costTime = System.currentTimeMillis() - startTime;
        sysLog.setCostTime(costTime);

        String responseStr = "";
        if (logAnnotation.saveResponse()) {
            try {
                responseStr = objectMapper.writeValueAsString(result);
                // 🎯 对响应结果进行敏感数据过滤
                responseStr = maskSensitiveData(responseStr);
            } catch (Exception e) {
                responseStr = "[返回值序列化失败]";
            }
        } else {
            responseStr = "[忽略保存返回值]";
        }
        sysLog.setResult(responseStr);

        // 异步保存正常执行日志
        sysLogService.saveLogAsync(sysLog);

//        log.info("[API Response] 操作内容: {} | 请求路径: {} | 耗时: {}ms | 返回值: {}",
//                sysLog.getOperation(), sysLog.getUrl(), costTime, responseStr);

        return result;
    }

    /**
     * 对 JSON 字符串中的敏感数据进行脱敏替换（支持不区分大小写）
     * 匹配字段如: password, token, phone, mobile, secret, payKey, cardNo
     *
     * @param json 原始 JSON 字符串
     * @return 脱敏后的 JSON 字符串
     */
    private String maskSensitiveData(String json) {
        if (json == null || json.isEmpty()) {
            return json;
        }
        // 正则表达式说明：
        // 1. (?i) 表示不区分大小写
        // 2. 第一组：获取键名（例如 "password": 或 "token" :）
        // 3. 第二组：匹配紧随其后的属性值（支持带双引号的字符串或普通数字/布尔值，直到遇到逗号、右括号或右中括号为止）
        String regex = "(?i)(\"(password|token|phone|mobile|secret|payKey|cardNo)\"\\s*:\\s*)(\"[^\"]*\"|[^,}\\]]+)";
        return json.replaceAll(regex, "$1\"******\"");
    }

    /**
     * 获取客户端真实IP
     */
    private String getIpAddr(HttpServletRequest request) {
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
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
package com.fiee.blog.common.aspect;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.modules.system.entity.SysLog;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.SysLogService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.IpUtils;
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
import java.util.regex.Pattern;

/**
 * 系统统一日志切面
 * 拦截所有标注了 @Log 注解的方法，采集审计元数据，并异步落库。
 * 内置敏感信息预编译正则脱敏与字段长度截断保护，防止大报文撑爆 tb_sys_log。
 */
@Aspect
@Component
@Slf4j
public class LogAspect {

    /**
     * 审计日志文本字段最大入库长度（字符数），超出自动截断防止 DB 膨胀或 Data too long 报错
     */
    private static final int MAX_LOG_TEXT_LENGTH = 2000;
    private static final String TRUNCATED_SUFFIX = "...[truncated]";

    /**
     * 预编译敏感字段脱敏正则（不区分大小写）
     * 匹配如: password, oldPassword, newPassword, token, phone, mobile, secret, payKey, cardNo, emailCode, verifyCode, code
     */
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(\"[^\"]*(password|token|phone|mobile|secret|payKey|cardNo|emailCode|verifyCode)\"\\s*:\\s*|\"code\"\\s*:\\s*)(\"[^\"]*\"|[^,}\\]]+)"
    );

    private final ObjectMapper objectMapper;
    private final SysLogService sysLogService;
    private final UserService userService;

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

        // 3. 初始化并填充日志对象的基础信息（统一复用 IpUtils）
        SysLog sysLog = new SysLog();
        sysLog.setIp(request != null ? IpUtils.getIpAddress(request) : "未知IP");
        sysLog.setUrl(request != null ? request.getRequestURI() : "未知URL");
        sysLog.setHttpMethod(request != null ? request.getMethod() : "未知Method");
        sysLog.setOperation(logAnnotation.value());
        sysLog.setMethod(className + "." + methodName + "()");
        sysLog.setCreateTime(LocalDateTime.now());

        // 4. 获取当前 Sa-Token 登录的用户信息（增加判空防 NPE）
        String operator = "未登录游客";
        try {
            if (StpUtil.isLogin()) {
                String id = StpUtil.getLoginIdAsString();
                User user = userService.getById(id);
                if (user != null && user.getUsername() != null) {
                    operator = user.getUsername();
                } else {
                    operator = "user#" + id;
                }
            }
        } catch (Exception e) {
            log.warn("读取操作人信息失败: {}", e.getMessage());
        }
        sysLog.setOperator(operator);

        // 5. 序列化请求参数、敏感信息脱敏并做长度截断保护
        String params;
        try {
            Object[] args = joinPoint.getArgs();
            List<Object> logArgs = new ArrayList<>();
            for (Object arg : args) {
                if (arg instanceof HttpServletRequest || arg instanceof HttpServletResponse || arg instanceof MultipartFile) {
                    continue;
                }
                logArgs.add(arg);
            }
            params = maskSensitiveData(objectMapper.writeValueAsString(logArgs));
            params = truncate(params, MAX_LOG_TEXT_LENGTH);
        } catch (Exception e) {
            params = "[参数序列化失败]";
        }
        sysLog.setParams(params);

        Object result;
        try {
            // 执行目标方法
            result = joinPoint.proceed();
            sysLog.setStatus(1); // 成功状态标记
        } catch (Throwable throwable) {
            long costTime = System.currentTimeMillis() - startTime;
            sysLog.setStatus(0); // 失败状态标记
            sysLog.setCostTime(costTime);
            sysLog.setExceptionInfo(truncate(throwable.getMessage(), MAX_LOG_TEXT_LENGTH));

            // 异步保存错误日志
            sysLogService.saveLogAsync(sysLog);

            log.error("[API Exception] 操作内容: {} | 请求路径: {} | 耗时: {}ms | 异常信息: {}",
                    sysLog.getOperation(), sysLog.getUrl(), costTime, throwable.getMessage(), throwable);
            throw throwable;
        }

        // 6. 计算耗时并按注解配置决定是否落库响应体（默认不落库，落库时也强制脱敏 + 截断）
        long costTime = System.currentTimeMillis() - startTime;
        sysLog.setCostTime(costTime);

        String responseStr;
        if (logAnnotation.saveResponse()) {
            try {
                responseStr = maskSensitiveData(objectMapper.writeValueAsString(result));
                responseStr = truncate(responseStr, MAX_LOG_TEXT_LENGTH);
            } catch (Exception e) {
                responseStr = "[返回值序列化失败]";
            }
        } else {
            responseStr = "[忽略保存返回值]";
        }
        sysLog.setResult(responseStr);

        // 异步保存正常执行日志
        sysLogService.saveLogAsync(sysLog);

        return result;
    }

    /**
     * 对 JSON 字符串中的敏感数据进行脱敏替换（使用预编译正则）
     */
    private String maskSensitiveData(String json) {
        if (json == null || json.isEmpty()) {
            return json;
        }
        return SENSITIVE_PATTERN.matcher(json).replaceAll("$1\"******\"");
    }

    /**
     * 安全截断超长文本，防止大请求/大响应撑爆数据库日志表
     */
    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - TRUNCATED_SUFFIX.length()) + TRUNCATED_SUFFIX;
    }
}

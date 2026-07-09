package com.fiee.blog.Interceptor;


import com.fiee.blog.modules.system.service.VisitLogService;
import com.fiee.blog.utils.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;


@Component
public class VisitInterceptor implements HandlerInterceptor {

    @Autowired
    private VisitLogService visitLogService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String uri = request.getRequestURI();

        // 🎯 核心逻辑：精准匹配路径
        // 1. 首页: 假设前台首页接口是 /api/v1/public/article/page 或者 / (根目录)
        // 2. 文章详情: 假设路径为 /api/v1/public/article/detail/xxx
        boolean isHomePage = uri.equals("/") || uri.contains("/public/article/page");
        boolean isArticleDetail = uri.contains("/public/article/detail/");

        if (isHomePage || isArticleDetail) {
            String ip = IpUtils.getIpAddress(request);
            String province = IpUtils.getProvince(ip);
            // 异步入库，保证不卡顿
            visitLogService.saveVisitLogAsync(ip, province);
        }

        return true;
    }
}
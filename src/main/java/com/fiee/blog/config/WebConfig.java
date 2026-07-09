package com.fiee.blog.config;


import com.fiee.blog.Interceptor.VisitInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private VisitInterceptor visitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(visitInterceptor)
                .addPathPatterns("/api/v1/public/**") // 🎯 只拦截前台公开接口，不拦截后台接口
                .excludePathPatterns("/api/v1/sys/login", "/api/v1/sys/config/all"); // 排除登录等不需要计数的接口
    }
}
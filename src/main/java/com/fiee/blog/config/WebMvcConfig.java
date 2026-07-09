package com.fiee.blog.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 设置允许跨域的路径
        registry.addMapping("/**")
                // 设置允许跨域请求的域名 (注意：Spring Boot 3.x 配合 allowCredentials 时必须用 allowedOriginPatterns)
                .allowedOriginPatterns("*")
                // 是否允许携带 Cookie (非常重要，后续哪怕接入 Sa-Token 或 Session 也依赖它)
                .allowCredentials(true)
                // 设置允许的方法
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                // 设置允许的 header 属性
                .allowedHeaders("*")
                // 跨域允许时间 (秒)，在此期间浏览器无需再次发送 OPTIONS 预检请求
                .maxAge(3600);
    }
}
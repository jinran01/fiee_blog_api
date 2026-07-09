package com.fiee.blog.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * 全局跨域及 OPTIONS 预检请求放行配置
 * 🎯 目的：在请求到达 Sa-Token 拦截器前，优先放行跨域预检请求，彻底解决前端 401 报错
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsFilter corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration config = new CorsConfiguration();

        // 1. 允许携带 Cookie/凭证等安全凭证
        config.setAllowCredentials(true);

        // 2. 允许跨域访问的前端源（Nuxt 默认运行在 localhost:3000）
        // 💡 提示：当 setAllowCredentials(true) 时，AllowedOrigin 不能设为 "*"，必须使用 Pattern
        config.addAllowedOriginPattern("*");

        // 3. 允许的自定义请求头（如：token, Content-Type, satoken 等）
        config.addAllowedHeader("*");

        // 4. 允许的 HTTP 请求方法（GET, POST, PUT, DELETE, OPTIONS）
        config.addAllowedMethod("*");

        // 5. 暴露哪些头部信息给前端（例如将 Sa-Token 的 token 头部暴露出来）
        config.addExposedHeader("satoken");

        // 6. 预检请求的有效期（秒），在此期间浏览器无需再次发起 OPTIONS 询问
        config.setMaxAge(3600L);

        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}
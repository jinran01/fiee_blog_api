package com.fiee.blog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局跨域及 OPTIONS 预检请求放行配置
 * 仅允许白名单域名跨域携带凭据，杜绝反射任意 Origin 导致的跨站安全漏洞
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "cors")
public class CorsConfig {

    /**
     * 允许跨域的前端源白名单（默认仅放行生产域名，dev/pro 环境通过 application-*.yaml 覆盖）
     */
    private List<String> allowedOrigins = new ArrayList<>(List.of(
            "https://www.aifiee.cn",
            "https://aifiee.cn",
            "https://admin.aifiee.cn"
    ));

    @Bean
    public CorsFilter corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration config = new CorsConfiguration();

        // 1. 允许携带凭据
        config.setAllowCredentials(true);

        // 2. 严格限制允许跨域的白名单源
        if (allowedOrigins != null) {
            for (String origin : allowedOrigins) {
                if (origin != null && !origin.isBlank()) {
                    config.addAllowedOrigin(origin.trim());
                }
            }
        }

        // 3. 允许的请求头与 HTTP 方法
        config.addAllowedHeader("*");
        config.addAllowedMethod("GET");
        config.addAllowedMethod("POST");
        config.addAllowedMethod("PUT");
        config.addAllowedMethod("DELETE");
        config.addAllowedMethod("OPTIONS");

        // 4. 暴露认证请求头给前端
        config.addExposedHeader("Authorization");

        // 5. 预检请求缓存 1 小时
        config.setMaxAge(3600L);

        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}

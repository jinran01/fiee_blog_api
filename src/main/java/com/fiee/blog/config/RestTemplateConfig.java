package com.fiee.blog.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 全局 RestTemplate 配置
 * 显式设置连接与读取超时，防止外部 HTTP 接口（如 GitHub/QQ OAuth、友链检测）慢响应拖死 Tomcat 线程。
 */
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000); // 连接超时 10 秒
        factory.setReadTimeout(15000);    // 读取响应超时 15 秒
        return new RestTemplate(factory);
    }
}

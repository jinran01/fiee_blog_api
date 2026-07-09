package com.fiee.blog.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springdoc.core.models.GroupedOpenApi;

@Configuration
public class SwaggerConfig {

    /**
     * 配置 OpenAPI 基础信息
     */
    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Fiee Blog API 文档")
                        .version("1.0.0")
                        .description("基于 Spring Boot 3.4 + MyBatis-Plus 的后端 API 接口文档")
                        .license(new License().name("Apache 2.0").url("[https://springdoc.org](https://springdoc.org)")));
    }

    /**
     * 定义全局 API 分组，并强制扫描指定包
     */
    @Bean
    public GroupedOpenApi publicApi() {
        return GroupedOpenApi.builder()
                .group("all-interfaces")
                // 确保这里是你的 Controller 所在的根包路径
                .packagesToScan("com.fiee.blog.modules")
                .build();
    }
}

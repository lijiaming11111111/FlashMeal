package com.school.flashmeal.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI Knife4jOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FlashMeal 快餐订餐系统 API 文档")
                        .description("FlashMeal 系统接口文档，包含用户、菜品、订单三大模块")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("开发者")));
    }
}

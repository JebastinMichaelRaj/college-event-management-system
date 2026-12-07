package com.college.events.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("College Event Management System API")
                .version("1.0.0")
                .description("Events, registrations, approvals, attendance and certificates. "
                        + "Authentication is session based: call POST /api/auth/login first, "
                        + "the browser keeps the JSESSIONID cookie and Swagger UI's 'Try it out' reuses it."));
    }
}

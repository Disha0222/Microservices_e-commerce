package com.shopmesh.ai.config;

import feign.RequestInterceptor;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiAndFeignConfig {

    @Bean
    public OpenAPI aiServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("ShopMesh Generative AI Service API")
                .version("1.0.0")
                .description("AI product copywriter, natural language catalog search, and RAG shopping assistant"));
    }

    @Bean
    public RequestInterceptor correlationIdFeignInterceptor() {
        return template -> {
            String correlationId = MDC.get("correlationId");
            if (correlationId != null && !correlationId.isBlank()) {
                template.header("X-Correlation-Id", correlationId);
            }
        };
    }
}

package com.shopmesh.delivery.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI deliveryServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("ShopMesh Delivery Service API")
                .version("1.0.0")
                .description("Shipment creation, tracking timeline, and delivery status updates"));
    }
}

package com.shopmesh.product.controller;

import com.shopmesh.product.config.GatewayHeaderAuthFilter;
import com.shopmesh.product.config.SecurityConfig;
import com.shopmesh.product.dto.PagedResponse;
import com.shopmesh.product.dto.ProductResponse;
import com.shopmesh.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {ProductController.class, InternalProductController.class})
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class})
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @Test
    void publicSearchReturnsProductsWithoutToken() throws Exception {
        ProductResponse p = new ProductResponse(
                1L, "Black Shoes", "Running", new BigDecimal("1799.00"), 10, "Footwear", null, true, Instant.now());
        when(productService.searchProducts(any(), any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(new PagedResponse<>(List.of(p), 0, 12, 1, 1));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Black Shoes"));
    }

    @Test
    void createProductWithoutHeadersReturns401() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cap\",\"description\":\"Cotton cap\",\"price\":499.00,\"stock\":10,\"category\":\"Apparel\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createProductAsCustomerReturns403() throws Exception {
        mockMvc.perform(post("/api/products")
                        .header("X-User-Id", "12")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cap\",\"description\":\"Cotton cap\",\"price\":499.00,\"stock\":10,\"category\":\"Apparel\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void createProductAsAdminReturns201() throws Exception {
        ProductResponse p = new ProductResponse(
                2L, "Cap", "Cotton cap", new BigDecimal("499.00"), 10, "Apparel", null, true, Instant.now());
        when(productService.createProduct(any())).thenReturn(p);

        mockMvc.perform(post("/api/products")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cap\",\"description\":\"Cotton cap\",\"price\":499.00,\"stock\":10,\"category\":\"Apparel\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2));
    }
}

package com.shopmesh.order.controller;

import com.shopmesh.order.config.GatewayHeaderAuthFilter;
import com.shopmesh.order.config.SecurityConfig;
import com.shopmesh.order.exception.DownstreamUnavailableException;
import com.shopmesh.order.exception.PaymentFailedException;
import com.shopmesh.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = OrderController.class)
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class})
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void getOrdersWithoutHeadersReturns401() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void getAnotherUsersOrderReturns403() throws Exception {
        when(orderService.getOrder(10L, 99L, false))
                .thenThrow(new AccessDeniedException("You do not have permission to view this order"));

        mockMvc.perform(get("/api/orders/10")
                        .header("X-User-Id", "99")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void productServiceDownReturns503() throws Exception {
        when(orderService.createOrder(eq(7L), any()))
                .thenThrow(new DownstreamUnavailableException("product-service is temporarily unavailable", new RuntimeException()));

        mockMvc.perform(post("/api/orders")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":1,\"quantity\":1}],\"shippingAddress\":\"Pune\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void paymentFailureReturns402() throws Exception {
        when(orderService.createOrder(eq(7L), any()))
                .thenThrow(new PaymentFailedException("Payment failed and stock restored"));

        mockMvc.perform(post("/api/orders")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":1,\"quantity\":1}],\"simulatePaymentFailure\":true}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402));
    }
}

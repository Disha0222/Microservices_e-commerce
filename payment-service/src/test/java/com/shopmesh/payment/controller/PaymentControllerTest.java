package com.shopmesh.payment.controller;

import com.shopmesh.payment.config.GatewayHeaderAuthFilter;
import com.shopmesh.payment.config.SecurityConfig;
import com.shopmesh.payment.dto.UpiIntentResponse;
import com.shopmesh.payment.entity.PaymentMethod;
import com.shopmesh.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PaymentController.class)
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class})
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @Test
    void upiIntentRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/payments/upi/intent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1999.00,\"method\":\"UPI_QR\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void upiIntentReturnsQrAndDeepLinksWhenAuthenticated() throws Exception {
        UpiIntentResponse intent = new UpiIntentResponse(
                "shopmesh.store@okaxis",
                "ShopMesh Store",
                "disha@okicici",
                new BigDecimal("1999.00"),
                PaymentMethod.UPI_COLLECT,
                "UPI-123456ABCDEF",
                "upi://pay?pa=shopmesh.store%40okaxis&am=1999.00&cu=INR",
                "tez://upi/pay?pa=shopmesh.store%40okaxis&am=1999.00&cu=INR",
                "phonepe://pay?pa=shopmesh.store%40okaxis&am=1999.00&cu=INR",
                "paytmmp://pay?pa=shopmesh.store%40okaxis&am=1999.00&cu=INR",
                "<svg></svg>",
                "Checkout"
        );
        when(paymentService.createUpiIntent(any())).thenReturn(intent);

        mockMvc.perform(post("/api/payments/upi/intent")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1999.00,\"method\":\"UPI_COLLECT\",\"customerUpiId\":\"disha@okicici\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionRef").value("UPI-123456ABCDEF"))
                .andExpect(jsonPath("$.upiUri").value("upi://pay?pa=shopmesh.store%40okaxis&am=1999.00&cu=INR"))
                .andExpect(jsonPath("$.qrSvg").value("<svg></svg>"));
    }
}

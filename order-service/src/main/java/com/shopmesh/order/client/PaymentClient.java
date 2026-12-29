package com.shopmesh.order.client;

import com.shopmesh.order.dto.ExternalDtos.PaymentRequest;
import com.shopmesh.order.dto.ExternalDtos.PaymentResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "payment-service", url = "${clients.payment-service.url:}")
public interface PaymentClient {

    @PostMapping("/internal/payments")
    PaymentResponse processPayment(@RequestBody PaymentRequest request);

    @PostMapping("/internal/payments/order/{orderId}/refund")
    PaymentResponse refundPayment(@PathVariable("orderId") Long orderId);
}

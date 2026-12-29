package com.shopmesh.payment.controller;

import com.shopmesh.payment.dto.PaymentRequest;
import com.shopmesh.payment.dto.PaymentResponse;
import com.shopmesh.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/payments")
@Tag(name = "Internal Payments", description = "Internal service-to-service payment processing")
public class InternalPaymentController {

    private final PaymentService paymentService;

    public InternalPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @Operation(summary = "Process mock payment for an order")
    public ResponseEntity<PaymentResponse> process(@Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(paymentService.processPayment(request));
    }

    @PostMapping("/order/{orderId}/refund")
    @Operation(summary = "Refund mock payment for a cancelled order")
    public ResponseEntity<PaymentResponse> refund(@PathVariable Long orderId) {
        return ResponseEntity.ok(paymentService.refundByOrderId(orderId));
    }
}

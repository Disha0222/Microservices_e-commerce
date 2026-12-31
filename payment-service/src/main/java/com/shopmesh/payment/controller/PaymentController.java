package com.shopmesh.payment.controller;

import com.shopmesh.payment.dto.PaymentResponse;
import com.shopmesh.payment.dto.UpiIntentRequest;
import com.shopmesh.payment.dto.UpiIntentResponse;
import com.shopmesh.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Order payment status, UPI QR generation, and receipts")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/upi/intent")
    @Operation(summary = "Generate standard NPCI UPI deep link and QR SVG for checkout")
    public ResponseEntity<UpiIntentResponse> createUpiIntent(@Valid @RequestBody UpiIntentRequest request) {
        return ResponseEntity.ok(paymentService.createUpiIntent(request));
    }

    @GetMapping("/order/{orderId}")
    @Operation(summary = "Get payment details by order ID (Owner or ADMIN)")
    public ResponseEntity<PaymentResponse> getByOrderId(
            @PathVariable Long orderId,
            Authentication authentication) {
        Long userId = Long.parseLong(authentication.getName());
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return ResponseEntity.ok(paymentService.getPaymentByOrderId(orderId, userId, isAdmin));
    }
}

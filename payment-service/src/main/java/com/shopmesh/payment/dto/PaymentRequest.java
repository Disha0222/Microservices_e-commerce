package com.shopmesh.payment.dto;

import com.shopmesh.payment.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PaymentRequest(
        @NotNull(message = "Order ID is required")
        Long orderId,

        @NotNull(message = "User ID is required")
        Long userId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be positive")
        BigDecimal amount,

        Boolean simulateFailure,

        PaymentMethod paymentMethod,

        @Size(max = 100, message = "UPI ID must be at most 100 characters")
        String upiId,

        @Size(max = 64, message = "UTR reference must be at most 64 characters")
        String utrReference,

        @Size(max = 64, message = "Transaction reference must be at most 64 characters")
        String transactionRef
) {
    public PaymentRequest(Long orderId, Long userId, BigDecimal amount, Boolean simulateFailure) {
        this(orderId, userId, amount, simulateFailure, PaymentMethod.CARD_DEMO, null, null, null);
    }

    public boolean shouldSimulateFailure() {
        return Boolean.TRUE.equals(simulateFailure);
    }
}

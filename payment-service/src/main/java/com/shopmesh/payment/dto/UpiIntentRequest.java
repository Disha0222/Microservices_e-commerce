package com.shopmesh.payment.dto;

import com.shopmesh.payment.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpiIntentRequest(
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be positive")
        BigDecimal amount,

        PaymentMethod method,

        @Size(max = 100, message = "UPI ID must be at most 100 characters")
        String customerUpiId,

        @Size(max = 80, message = "Order note must be at most 80 characters")
        String orderNote
) {
}

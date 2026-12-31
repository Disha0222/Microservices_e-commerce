package com.shopmesh.payment.dto;

import com.shopmesh.payment.entity.Payment;
import com.shopmesh.payment.entity.PaymentMethod;
import com.shopmesh.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long orderId,
        Long userId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        String transactionRef,
        String upiId,
        String upiUri,
        String utrReference,
        String failureReason,
        Instant createdAt
) {
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                payment.getTransactionRef(),
                payment.getUpiId(),
                payment.getUpiUri(),
                payment.getUtrReference(),
                payment.getFailureReason(),
                payment.getCreatedAt()
        );
    }
}

package com.shopmesh.order.dto;

import java.math.BigDecimal;

public record ExternalDtos() {
    public record ProductSummary(
            Long id,
            String name,
            String description,
            BigDecimal price,
            Integer stock,
            String category,
            boolean active
    ) {}

    public record StockAdjustmentRequest(Integer delta) {}

    public record PaymentRequest(
            Long orderId,
            Long userId,
            BigDecimal amount,
            boolean simulateFailure,
            String paymentMethod,
            String upiId,
            String utrReference,
            String transactionRef
    ) {
        public PaymentRequest(Long orderId, Long userId, BigDecimal amount, boolean simulateFailure) {
            this(orderId, userId, amount, simulateFailure, null, null, null, null);
        }
    }

    public record PaymentResponse(
            Long id,
            Long orderId,
            Long userId,
            BigDecimal amount,
            String paymentMethod,
            String status,
            String transactionRef,
            String upiId,
            String upiUri,
            String utrReference,
            String failureReason
    ) {}

    public record CreateDeliveryRequest(Long orderId, Long userId, String shippingAddress) {}

    public record DeliveryResponse(Long id, Long orderId, String trackingNumber, String status) {}

    public record OrderStatusUpdateRequest(String status) {}
}

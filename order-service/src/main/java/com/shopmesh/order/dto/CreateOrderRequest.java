package com.shopmesh.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @NotEmpty(message = "Order must contain at least one item")
        List<@Valid OrderItemRequest> items,

        @Size(max = 500, message = "Shipping address must be at most 500 characters")
        String shippingAddress,

        Boolean simulatePaymentFailure
) {
    public boolean shouldSimulatePaymentFailure() {
        return Boolean.TRUE.equals(simulatePaymentFailure);
    }

    public record OrderItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            Integer quantity
    ) {
    }
}

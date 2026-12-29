package com.shopmesh.product.dto;

import jakarta.validation.constraints.NotNull;

public record StockAdjustmentRequest(
        @NotNull(message = "Stock delta is required")
        Integer delta
) {
}

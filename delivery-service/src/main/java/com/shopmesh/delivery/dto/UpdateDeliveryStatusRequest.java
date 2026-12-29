package com.shopmesh.delivery.dto;

import com.shopmesh.delivery.entity.DeliveryStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateDeliveryStatusRequest(
        @NotNull(message = "Status is required")
        DeliveryStatus status,

        @Size(max = 150, message = "Location must be at most 150 characters")
        String location,

        @Size(max = 300, message = "Notes must be at most 300 characters")
        String notes
) {
}

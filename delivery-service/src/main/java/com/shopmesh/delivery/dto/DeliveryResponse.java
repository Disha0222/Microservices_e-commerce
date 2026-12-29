package com.shopmesh.delivery.dto;

import com.shopmesh.delivery.entity.Delivery;
import com.shopmesh.delivery.entity.DeliveryEvent;
import com.shopmesh.delivery.entity.DeliveryStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record DeliveryResponse(
        Long id,
        Long orderId,
        Long userId,
        String trackingNumber,
        String carrier,
        String shippingAddress,
        DeliveryStatus status,
        LocalDate estimatedDelivery,
        Instant createdAt,
        Instant updatedAt,
        List<DeliveryEventDto> events
) {
    public record DeliveryEventDto(
            Long id,
            DeliveryStatus status,
            String location,
            String notes,
            Instant occurredAt
    ) {
        public static DeliveryEventDto from(DeliveryEvent event) {
            return new DeliveryEventDto(
                    event.getId(),
                    event.getStatus(),
                    event.getLocation(),
                    event.getNotes(),
                    event.getOccurredAt()
            );
        }
    }

    public static DeliveryResponse from(Delivery delivery) {
        List<DeliveryEventDto> eventDtos = delivery.getEvents().stream()
                .map(DeliveryEventDto::from)
                .toList();
        return new DeliveryResponse(
                delivery.getId(),
                delivery.getOrderId(),
                delivery.getUserId(),
                delivery.getTrackingNumber(),
                delivery.getCarrier(),
                delivery.getShippingAddress(),
                delivery.getStatus(),
                delivery.getEstimatedDelivery(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt(),
                eventDtos
        );
    }
}

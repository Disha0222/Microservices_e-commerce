package com.shopmesh.order.dto;

import com.shopmesh.order.entity.Order;
import com.shopmesh.order.entity.OrderItem;
import com.shopmesh.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        Long userId,
        OrderStatus status,
        BigDecimal total,
        String shippingAddress,
        String trackingNumber,
        Instant createdAt,
        List<OrderItemResponse> items
) {
    public record OrderItemResponse(
            Long id,
            Long productId,
            String nameSnapshot,
            BigDecimal priceSnapshot,
            Integer quantity
    ) {
        public static OrderItemResponse from(OrderItem item) {
            return new OrderItemResponse(
                    item.getId(),
                    item.getProductId(),
                    item.getNameSnapshot(),
                    item.getPriceSnapshot(),
                    item.getQuantity()
            );
        }
    }

    public static OrderResponse from(Order order) {
        List<OrderItemResponse> itemDtos = order.getItems().stream()
                .map(OrderItemResponse::from)
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getUserId(),
                order.getStatus(),
                order.getTotal(),
                order.getShippingAddress(),
                order.getTrackingNumber(),
                order.getCreatedAt(),
                itemDtos
        );
    }
}

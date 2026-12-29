package com.shopmesh.order.controller;

import com.shopmesh.order.dto.ExternalDtos.OrderStatusUpdateRequest;
import com.shopmesh.order.dto.OrderResponse;
import com.shopmesh.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/orders")
@Tag(name = "Internal Orders", description = "Internal delivery status synchronization")
public class InternalOrderController {

    private final OrderService orderService;

    public InternalOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Synchronize order status from delivery-service")
    public ResponseEntity<OrderResponse> syncStatus(
            @PathVariable Long id,
            @RequestBody OrderStatusUpdateRequest request) {
        return ResponseEntity.ok(orderService.syncStatusFromDelivery(id, request.status()));
    }
}

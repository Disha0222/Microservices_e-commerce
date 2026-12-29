package com.shopmesh.delivery.controller;

import com.shopmesh.delivery.dto.CreateDeliveryRequest;
import com.shopmesh.delivery.dto.DeliveryResponse;
import com.shopmesh.delivery.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/deliveries")
@Tag(name = "Internal Deliveries", description = "Internal order fulfillment endpoints")
public class InternalDeliveryController {

    private final DeliveryService deliveryService;

    public InternalDeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    @Operation(summary = "Schedule shipment for a paid order")
    public ResponseEntity<DeliveryResponse> create(@Valid @RequestBody CreateDeliveryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(deliveryService.createDelivery(request));
    }

    @PostMapping("/order/{orderId}/cancel")
    @Operation(summary = "Cancel shipment for a cancelled order")
    public ResponseEntity<DeliveryResponse> cancel(@PathVariable Long orderId) {
        return ResponseEntity.ok(deliveryService.cancelByOrderId(orderId));
    }
}

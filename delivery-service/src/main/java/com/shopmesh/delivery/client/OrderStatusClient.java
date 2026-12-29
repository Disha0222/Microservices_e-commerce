package com.shopmesh.delivery.client;

import com.shopmesh.delivery.dto.OrderStatusSyncRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "order-service", url = "${clients.order-service.url:}")
public interface OrderStatusClient {

    @PatchMapping("/internal/orders/{orderId}/status")
    void updateOrderStatus(@PathVariable("orderId") Long orderId, @RequestBody OrderStatusSyncRequest request);
}

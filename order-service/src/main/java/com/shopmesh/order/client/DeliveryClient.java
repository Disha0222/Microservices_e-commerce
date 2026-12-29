package com.shopmesh.order.client;

import com.shopmesh.order.dto.ExternalDtos.CreateDeliveryRequest;
import com.shopmesh.order.dto.ExternalDtos.DeliveryResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "delivery-service", url = "${clients.delivery-service.url:}")
public interface DeliveryClient {

    @PostMapping("/internal/deliveries")
    DeliveryResponse createDelivery(@RequestBody CreateDeliveryRequest request);

    @PostMapping("/internal/deliveries/order/{orderId}/cancel")
    DeliveryResponse cancelDelivery(@PathVariable("orderId") Long orderId);
}

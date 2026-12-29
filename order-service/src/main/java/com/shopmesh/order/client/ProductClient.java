package com.shopmesh.order.client;

import com.shopmesh.order.dto.ExternalDtos.ProductSummary;
import com.shopmesh.order.dto.ExternalDtos.StockAdjustmentRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "product-service", url = "${clients.product-service.url:}")
public interface ProductClient {

    @GetMapping("/api/products/{id}")
    ProductSummary getProduct(@PathVariable("id") Long id);

    @PatchMapping("/internal/products/{id}/stock")
    ProductSummary adjustStock(@PathVariable("id") Long id, @RequestBody StockAdjustmentRequest request);
}

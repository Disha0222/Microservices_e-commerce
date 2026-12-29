package com.shopmesh.product.controller;

import com.shopmesh.product.dto.ProductResponse;
import com.shopmesh.product.dto.StockAdjustmentRequest;
import com.shopmesh.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/products")
@Tag(name = "Internal Product Stock", description = "Internal service-to-service atomic stock endpoints")
public class InternalProductController {

    private final ProductService productService;

    public InternalProductController(ProductService productService) {
        this.productService = productService;
    }

    @PatchMapping("/{id}/stock")
    @Operation(summary = "Atomically reserve (negative delta) or release (positive delta) product stock")
    public ResponseEntity<ProductResponse> adjustStock(
            @PathVariable Long id,
            @Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.ok(productService.adjustStock(id, request.delta()));
    }
}

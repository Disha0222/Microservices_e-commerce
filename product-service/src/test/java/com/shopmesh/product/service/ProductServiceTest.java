package com.shopmesh.product.service;

import com.shopmesh.product.dto.ProductRequest;
import com.shopmesh.product.dto.ProductResponse;
import com.shopmesh.product.entity.Product;
import com.shopmesh.product.exception.InsufficientStockException;
import com.shopmesh.product.exception.ProductNotFoundException;
import com.shopmesh.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository);
    }

    @Test
    void createProductSavesAndReturnsDto() {
        ProductRequest request = new ProductRequest(
                "Running Shoes", "Lightweight mesh", new BigDecimal("1799.00"), 15, "Footwear", null);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });

        ProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.price()).isEqualByComparingTo("1799.00");
        assertThat(response.active()).isTrue();
    }

    @Test
    void adjustStockNegativeReservesAtomically() {
        Product product = new Product("Shoes", "Desc", new BigDecimal("1500.00"), 8, "Footwear", null);
        product.setId(10L);
        when(productRepository.decrementStockIfAvailable(10L, 2)).thenReturn(1);
        when(productRepository.findById(10L)).thenReturn(Optional.of(product));

        ProductResponse response = productService.adjustStock(10L, -2);

        assertThat(response.stock()).isEqualTo(8);
        verify(productRepository).decrementStockIfAvailable(10L, 2);
    }

    @Test
    void adjustStockThrowsConflictWhenInsufficient() {
        Product product = new Product("Shoes", "Desc", new BigDecimal("1500.00"), 1, "Footwear", null);
        product.setId(10L);
        when(productRepository.decrementStockIfAvailable(10L, 5)).thenReturn(0);
        when(productRepository.findByIdAndActiveTrue(10L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> productService.adjustStock(10L, -5))
                .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void softDeleteMarksInactive() {
        Product product = new Product("Shoes", "Desc", new BigDecimal("1500.00"), 5, "Footwear", null);
        product.setId(3L);
        when(productRepository.findByIdAndActiveTrue(3L)).thenReturn(Optional.of(product));

        productService.softDeleteProduct(3L);

        assertThat(product.isActive()).isFalse();
        verify(productRepository).save(product);
    }

    @Test
    void getMissingProductThrowsNotFound() {
        when(productRepository.findByIdAndActiveTrue(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProduct(99L))
                .isInstanceOf(ProductNotFoundException.class);
    }
}

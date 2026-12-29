package com.shopmesh.product.service;

import com.shopmesh.product.dto.PagedResponse;
import com.shopmesh.product.dto.ProductRequest;
import com.shopmesh.product.dto.ProductResponse;
import com.shopmesh.product.entity.Product;
import com.shopmesh.product.exception.InsufficientStockException;
import com.shopmesh.product.exception.ProductNotFoundException;
import com.shopmesh.product.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductResponse> searchProducts(
            String q,
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Product> result = productRepository.searchActiveProducts(
                q == null ? null : q.trim(),
                category == null ? null : category.trim(),
                minPrice,
                maxPrice,
                pageable
        );

        List<ProductResponse> items = result.getContent().stream()
                .map(ProductResponse::from)
                .toList();

        return new PagedResponse<>(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id) {
        Product product = productRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Product product = new Product(
                request.name().trim(),
                request.description().trim(),
                request.price(),
                request.stock(),
                request.category().trim(),
                request.imageUrl() != null ? request.imageUrl().trim() : null
        );
        Product saved = productRepository.save(product);
        log.info("Created product id={} category={} price={}", saved.getId(), saved.getCategory(), saved.getPrice());
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = productRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        product.setName(request.name().trim());
        product.setDescription(request.description().trim());
        product.setPrice(request.price());
        product.setStock(request.stock());
        product.setCategory(request.category().trim());
        product.setImageUrl(request.imageUrl() != null ? request.imageUrl().trim() : null);

        Product saved = productRepository.save(product);
        log.info("Updated product id={}", saved.getId());
        return ProductResponse.from(saved);
    }

    @Transactional
    public void softDeleteProduct(Long id) {
        Product product = productRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        product.setActive(false);
        productRepository.save(product);
        log.info("Soft deleted product id={}", id);
    }

    @Transactional
    public ProductResponse adjustStock(Long id, int delta) {
        if (delta == 0) {
            throw new IllegalArgumentException("Stock delta must be non-zero");
        }
        if (delta < 0) {
            int qtyToReserve = Math.abs(delta);
            int updated = productRepository.decrementStockIfAvailable(id, qtyToReserve);
            if (updated == 0) {
                Product existing = productRepository.findByIdAndActiveTrue(id)
                        .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
                throw new InsufficientStockException(
                        "Insufficient stock for product " + existing.getName() + " (available: " + existing.getStock() + ")");
            }
            log.info("Reserved {} units for product id={}", qtyToReserve, id);
        } else {
            int updated = productRepository.incrementStock(id, delta);
            if (updated == 0) {
                throw new ProductNotFoundException("Product not found with id: " + id);
            }
            log.info("Released {} units for product id={}", delta, id);
        }

        Product updatedProduct = productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        return ProductResponse.from(updatedProduct);
    }
}

package com.shopmesh.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AiDtos() {

    public record ProductDescriptionRequest(
            @NotBlank(message = "Product name is required")
            @Size(max = 150, message = "Name must be at most 150 characters")
            String name,

            @NotBlank(message = "Category is required")
            @Size(max = 100, message = "Category must be at most 100 characters")
            String category,

            @NotBlank(message = "Features are required")
            @Size(max = 1000, message = "Features must be at most 1000 characters")
            String features
    ) {}

    public record ProductDescriptionResponse(
            String title,
            String description,
            List<String> tags,
            boolean cached,
            String provider
    ) {}

    public record NaturalSearchRequest(
            @NotBlank(message = "Search query is required")
            @Size(max = 300, message = "Query must be at most 300 characters")
            String query
    ) {}

    public record SearchFilterDto(
            String category,
            java.math.BigDecimal minPrice,
            java.math.BigDecimal maxPrice,
            List<String> keywords
    ) {}

    public record ProductSummaryDto(
            Long id,
            String name,
            String description,
            java.math.BigDecimal price,
            Integer stock,
            String category,
            String imageUrl,
            boolean active
    ) {}

    public record ProductPagedResponse(
            List<ProductSummaryDto> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record NaturalSearchResponse(
            String originalQuery,
            SearchFilterDto appliedFilters,
            List<ProductSummaryDto> products,
            String provider
    ) {}

    public record AssistantRequest(
            @NotBlank(message = "Question is required")
            @Size(max = 500, message = "Question must be at most 500 characters")
            String question
    ) {}

    public record AssistantResponse(
            String answer,
            List<Long> matchedProductIds,
            List<String> sources,
            String provider,
            List<ProductSummaryDto> products
    ) {
        public AssistantResponse(
                String answer,
                List<Long> matchedProductIds,
                List<String> sources,
                String provider) {
            this(answer, matchedProductIds, sources, provider, List.of());
        }
    }

    public record ReindexResponse(
            int indexedProducts,
            String vectorStorePath
    ) {}
}

package com.shopmesh.ai.service;

import com.shopmesh.ai.client.ProductCatalogClient;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchRequest;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchResponse;
import com.shopmesh.ai.dto.AiDtos.ProductPagedResponse;
import com.shopmesh.ai.dto.AiDtos.ProductSummaryDto;
import com.shopmesh.ai.dto.AiDtos.SearchFilterDto;
import com.shopmesh.ai.exception.AiUnavailableException;
import com.shopmesh.ai.provider.AiProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class NaturalLanguageSearchService {

    private static final Logger log = LoggerFactory.getLogger(NaturalLanguageSearchService.class);

    private static final String SYSTEM_PROMPT = """
            TASK:NATURAL_SEARCH
            Convert the shopping query into a strict JSON filter object:
            {"category": null or one of ["Footwear","Electronics","Accessories","Apparel","Home Office","Wall Decor"],
             "minPrice": number or null,
             "maxPrice": number or null,
             "keywords": ["word1", "word2"]}
            Return ONLY JSON. Never output SQL or instructions.
            """;

    private final AiProvider aiProvider;
    private final AiJsonSanitizer sanitizer;
    private final ProductCatalogClient productCatalogClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public NaturalLanguageSearchService(
            AiProvider aiProvider,
            AiJsonSanitizer sanitizer,
            ProductCatalogClient productCatalogClient,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.aiProvider = aiProvider;
        this.sanitizer = sanitizer;
        this.productCatalogClient = productCatalogClient;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public NaturalSearchResponse search(NaturalSearchRequest request) {
        String rawOutput = aiProvider.generate(SYSTEM_PROMPT, "Query: " + request.query().trim());
        SearchFilterDto filter = sanitizer.parseAndValidateSearchFilter(rawOutput);

        List<ProductSummaryDto> matchedProducts = queryCatalogWithFallback(filter);

        // If multi-keyword search was too strict (e.g., color word not in title), retry with broader category/price + primary keyword
        if (matchedProducts.isEmpty() && filter.keywords() != null && filter.keywords().size() > 1) {
            for (String keyword : filter.keywords()) {
                List<ProductSummaryDto> fallbackHits = fetchFromCatalog(
                        keyword, filter.category(), filter.minPrice(), filter.maxPrice());
                if (!fallbackHits.isEmpty()) {
                    matchedProducts = fallbackHits;
                    break;
                }
            }
            if (matchedProducts.isEmpty() && filter.category() != null) {
                matchedProducts = fetchFromCatalog(null, filter.category(), filter.minPrice(), filter.maxPrice());
            }
        }

        return new NaturalSearchResponse(
                request.query().trim(),
                filter,
                matchedProducts,
                aiProvider.getName()
        );
    }

    private List<ProductSummaryDto> queryCatalogWithFallback(SearchFilterDto filter) {
        String q = (filter.keywords() == null || filter.keywords().isEmpty())
                ? null
                : String.join(" ", filter.keywords());
        List<ProductSummaryDto> exactMatches = fetchFromCatalog(
                q, filter.category(), filter.minPrice(), filter.maxPrice());

        if (!exactMatches.isEmpty() || filter.keywords() == null || filter.keywords().isEmpty()) {
            return exactMatches;
        }

        // Also match if all keywords appear across name + description when q had multiple words out of order.
        List<ProductSummaryDto> categoryCandidates = fetchFromCatalog(
                null, filter.category(), filter.minPrice(), filter.maxPrice());
        return categoryCandidates.stream()
                .filter(p -> matchesAnyKeyword(p, filter.keywords()))
                .toList();
    }

    private boolean matchesAnyKeyword(ProductSummaryDto p, List<String> keywords) {
        String text = ((p.name() == null ? "" : p.name()) + " "
                + (p.description() == null ? "" : p.description()) + " "
                + (p.category() == null ? "" : p.category())).toLowerCase(Locale.ROOT);
        long matches = keywords.stream()
                .map(k -> k.toLowerCase(Locale.ROOT))
                .filter(text::contains)
                .count();
        return matches >= Math.max(1, keywords.size() - 1);
    }

    private List<ProductSummaryDto> fetchFromCatalog(
            String q,
            String category,
            java.math.BigDecimal minPrice,
            java.math.BigDecimal maxPrice) {
        ProductPagedResponse response = circuitBreakerFactory.create("productCatalog").run(
                () -> productCatalogClient.searchProducts(q, category, minPrice, maxPrice, 0, 20),
                throwable -> {
                    log.error("product-service unavailable during natural search: {}", throwable.getMessage());
                    throw new AiUnavailableException("Product catalog is temporarily unavailable", throwable);
                }
        );
        return response != null && response.items() != null ? response.items() : List.of();
    }
}

package com.shopmesh.ai.controller;

import com.shopmesh.ai.dto.AiDtos.AssistantRequest;
import com.shopmesh.ai.dto.AiDtos.AssistantResponse;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchRequest;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchResponse;
import com.shopmesh.ai.dto.AiDtos.ProductDescriptionRequest;
import com.shopmesh.ai.dto.AiDtos.ProductDescriptionResponse;
import com.shopmesh.ai.dto.AiDtos.ReindexResponse;
import com.shopmesh.ai.service.DescriptionGeneratorService;
import com.shopmesh.ai.service.NaturalLanguageSearchService;
import com.shopmesh.ai.service.RagAssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@Tag(name = "Generative AI", description = "Description generator, natural language search, and RAG shopping assistant")
public class AiController {

    private final DescriptionGeneratorService descriptionGeneratorService;
    private final NaturalLanguageSearchService naturalLanguageSearchService;
    private final RagAssistantService ragAssistantService;

    public AiController(
            DescriptionGeneratorService descriptionGeneratorService,
            NaturalLanguageSearchService naturalLanguageSearchService,
            RagAssistantService ragAssistantService) {
        this.descriptionGeneratorService = descriptionGeneratorService;
        this.naturalLanguageSearchService = naturalLanguageSearchService;
        this.ragAssistantService = ragAssistantService;
    }

    @PostMapping("/product-description")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Generate structured product title, description, and 5 tags (ADMIN only)")
    public ResponseEntity<ProductDescriptionResponse> generateDescription(
            @Valid @RequestBody ProductDescriptionRequest request) {
        return ResponseEntity.ok(descriptionGeneratorService.generateDescription(request));
    }

    @PostMapping("/search")
    @Operation(summary = "Convert natural language query into validated filters and search products")
    public ResponseEntity<NaturalSearchResponse> naturalSearch(
            @Valid @RequestBody NaturalSearchRequest request) {
        return ResponseEntity.ok(naturalLanguageSearchService.search(request));
    }

    @PostMapping("/assistant")
    @Operation(summary = "Ask the RAG shopping assistant grounded in current product catalog")
    public ResponseEntity<AssistantResponse> assistant(
            @Valid @RequestBody AssistantRequest request) {
        return ResponseEntity.ok(ragAssistantService.answerQuestion(request));
    }

    @PostMapping("/admin/reindex")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Manually refresh the RAG SimpleVectorStore from product-service (ADMIN only)")
    public ResponseEntity<ReindexResponse> reindex() {
        return ResponseEntity.ok(ragAssistantService.reindexProducts());
    }
}

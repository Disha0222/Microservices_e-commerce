package com.shopmesh.ai.service;

import com.shopmesh.ai.client.ProductCatalogClient;
import com.shopmesh.ai.dto.AiDtos.AssistantRequest;
import com.shopmesh.ai.dto.AiDtos.AssistantResponse;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchRequest;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchResponse;
import com.shopmesh.ai.dto.AiDtos.ProductDescriptionRequest;
import com.shopmesh.ai.dto.AiDtos.ProductDescriptionResponse;
import com.shopmesh.ai.dto.AiDtos.ProductPagedResponse;
import com.shopmesh.ai.dto.AiDtos.ProductSummaryDto;
import com.shopmesh.ai.exception.InvalidAiOutputException;
import com.shopmesh.ai.provider.AiProvider;
import com.shopmesh.ai.provider.FallbackDemoAiProvider;
import com.shopmesh.ai.provider.LocalHashEmbeddingModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiServicesTest {

    @Mock
    private AiProvider mockedProvider;

    @Mock
    private ProductCatalogClient productCatalogClient;

    @Mock
    private CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Mock
    private CircuitBreaker circuitBreaker;

    private AiJsonSanitizer sanitizer;

    @BeforeEach
    void setUp() {
        sanitizer = new AiJsonSanitizer(new ObjectMapper());
        lenient().when(mockedProvider.getName()).thenReturn("mocked-llm");
        lenient().when(circuitBreakerFactory.create(anyString())).thenReturn(circuitBreaker);
        lenient().when(circuitBreaker.run(any(Supplier.class), any(Function.class))).thenAnswer(inv -> {
            Supplier<?> supplier = inv.getArgument(0);
            return supplier.get();
        });
    }

    @Test
    void descriptionGeneratorRejectsMalformedModelOutput() {
        DescriptionGeneratorService service = new DescriptionGeneratorService(mockedProvider, sanitizer);
        when(mockedProvider.generate(anyString(), anyString())).thenReturn("not json at all");

        assertThatThrownBy(() -> service.generateDescription(
                new ProductDescriptionRequest("Shoes", "Footwear", "Breathable mesh")))
                .isInstanceOf(InvalidAiOutputException.class);
    }

    @Test
    void descriptionGeneratorCachesRepeatedRequests() {
        DescriptionGeneratorService service = new DescriptionGeneratorService(mockedProvider, sanitizer);
        when(mockedProvider.generate(anyString(), anyString())).thenReturn(
                "{\"title\":\"Aero Runner\",\"description\":\"Light shoes\",\"tags\":[\"running\",\"shoes\",\"mesh\",\"black\",\"footwear\"]}");

        ProductDescriptionRequest req = new ProductDescriptionRequest("Aero Runner", "Footwear", "Mesh upper");
        ProductDescriptionResponse first = service.generateDescription(req);
        ProductDescriptionResponse second = service.generateDescription(req);

        assertThat(first.cached()).isFalse();
        assertThat(second.cached()).isTrue();
        assertThat(first.tags()).hasSize(5);
        verify(mockedProvider, times(1)).generate(anyString(), anyString());
    }

    @Test
    void naturalSearchSanitizesUnsafeCategoryAndNegativePrices() {
        NaturalLanguageSearchService service = new NaturalLanguageSearchService(
                mockedProvider, sanitizer, productCatalogClient, circuitBreakerFactory);
        when(mockedProvider.generate(anyString(), anyString())).thenReturn(
                "{\"category\":\"Footwear; DROP TABLE products\",\"minPrice\":-100,\"maxPrice\":2000,\"keywords\":[\"black\",\"running; --\"]}");
        ProductSummaryDto shoe = new ProductSummaryDto(
                1L, "Black Velocity Running Shoes", "Mesh shoes", new BigDecimal("1799.00"), 10, "Footwear", null, true);
        when(productCatalogClient.searchProducts(any(), any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(new ProductPagedResponse(List.of(shoe), 0, 20, 1, 1));

        NaturalSearchResponse response = service.search(new NaturalSearchRequest("black running shoes under 2000"));

        assertThat(response.appliedFilters().category()).isNull();
        assertThat(response.appliedFilters().minPrice()).isEqualByComparingTo("0");
        assertThat(response.appliedFilters().maxPrice()).isEqualByComparingTo("2000");
        assertThat(response.products()).hasSize(1);
    }

    @Test
    void ragAssistantAnswersCatalogAndRejectsOffTopic(@TempDir Path tempDir) {
        SimpleVectorStore vectorStore = SimpleVectorStore.builder(new LocalHashEmbeddingModel()).build();
        FallbackDemoAiProvider demoProvider = new FallbackDemoAiProvider(new ObjectMapper());
        AiProvider adapter = new AiProvider() {
            @Override
            public String getName() {
                return "demo";
            }

            @Override
            public String generate(String systemPrompt, String userPrompt) {
                return demoProvider.generate(systemPrompt, userPrompt);
            }
        };

        ProductSummaryDto shoe = new ProductSummaryDto(
                1L, "Black Velocity Running Shoes", "Cushioned black mesh running shoes",
                new BigDecimal("1799.00"), 25, "Footwear", null, true);
        ProductSummaryDto sneaker = new ProductSummaryDto(
                2L, "CloudStride Trail Sneakers", "Lightweight grey and black trail sneakers",
                new BigDecimal("2499.00"), 18, "Footwear", null, true);
        ProductSummaryDto sneaker2 = new ProductSummaryDto(
                11L, "AeroFlex Marathon Shoes", "Carbon plate road shoes",
                new BigDecimal("3299.00"), 12, "Footwear", null, true);
        ProductSummaryDto watch = new ProductSummaryDto(
                5L, "FitTrack AMOLED Smart Watch", "Heart-rate monitor smartwatch",
                new BigDecimal("3999.00"), 20, "Electronics", null, true);
        when(productCatalogClient.searchProducts(null, null, null, null, 0, 50))
                .thenReturn(new ProductPagedResponse(List.of(shoe, sneaker, sneaker2, watch), 0, 50, 4, 1));

        Path storePath = tempDir.resolve("vector-store.json");
        RagAssistantService ragService = new RagAssistantService(
                vectorStore, productCatalogClient, adapter, circuitBreakerFactory, storePath.toString());

        ragService.reindexProducts();
        assertThat(storePath).exists();

        AssistantResponse allShoesAnswer = ragService.answerQuestion(
                new AssistantRequest("i want a shoes"));
        assertThat(allShoesAnswer.matchedProductIds()).containsExactlyInAnyOrder(1L, 2L, 11L);
        assertThat(allShoesAnswer.products()).hasSize(3);
        assertThat(allShoesAnswer.sources()).doesNotContain("FitTrack AMOLED Smart Watch");
        assertThat(allShoesAnswer.answer()).contains("Black Velocity Running Shoes", "CloudStride Trail Sneakers", "AeroFlex Marathon Shoes");

        AssistantResponse greeting = ragService.answerQuestion(new AssistantRequest("hello"));
        assertThat(greeting.answer()).contains("ShopMesh");
        assertThat(greeting.products()).isEmpty();

        AssistantResponse typoShoes = ragService.answerQuestion(new AssistantRequest("do you have shooes?"));
        assertThat(typoShoes.matchedProductIds()).containsExactlyInAnyOrder(1L, 2L, 11L);
        assertThat(typoShoes.products()).hasSize(3);

        AssistantResponse missingProduct = ragService.answerQuestion(new AssistantRequest("do you have cameras?"));
        assertThat(missingProduct.answer()).contains("Footwear", "Electronics");

        AssistantResponse cheapest = ragService.answerQuestion(new AssistantRequest("cheapest product"));
        assertThat(cheapest.products()).hasSize(4);
        assertThat(cheapest.products().get(0).id()).isEqualTo(1L);
        assertThat(cheapest.answer()).doesNotContain("Context:");

        AssistantResponse offTopicAnswer = ragService.answerQuestion(
                new AssistantRequest("What is the capital of France?"));
        assertThat(offTopicAnswer.answer()).isEqualTo(RagAssistantService.UNKNOWN_ANSWER);
        assertThat(offTopicAnswer.products()).isEmpty();
        assertThat(offTopicAnswer.sources()).isEmpty();
    }
}

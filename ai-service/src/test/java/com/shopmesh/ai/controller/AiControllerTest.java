package com.shopmesh.ai.controller;

import com.shopmesh.ai.config.AiRateLimitFilter;
import com.shopmesh.ai.config.GatewayHeaderAuthFilter;
import com.shopmesh.ai.config.SecurityConfig;
import com.shopmesh.ai.dto.AiDtos.NaturalSearchResponse;
import com.shopmesh.ai.dto.AiDtos.ProductDescriptionResponse;
import com.shopmesh.ai.dto.AiDtos.SearchFilterDto;
import com.shopmesh.ai.service.DescriptionGeneratorService;
import com.shopmesh.ai.service.NaturalLanguageSearchService;
import com.shopmesh.ai.service.RagAssistantService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AiController.class)
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class, AiRateLimitFilter.class})
class AiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DescriptionGeneratorService descriptionGeneratorService;

    @MockitoBean
    private NaturalLanguageSearchService naturalLanguageSearchService;

    @MockitoBean
    private RagAssistantService ragAssistantService;

    @Test
    void naturalSearchIsPublic() throws Exception {
        when(naturalLanguageSearchService.search(any())).thenReturn(
                new NaturalSearchResponse(
                        "running shoes under 2000",
                        new SearchFilterDto("Footwear", null, new BigDecimal("2000"), List.of("running", "shoes")),
                        List.of(),
                        "demo"
                ));

        mockMvc.perform(post("/api/ai/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"running shoes under 2000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedFilters.category").value("Footwear"));
    }

    @Test
    void assistantWithoutTokenHeadersReturns401() throws Exception {
        mockMvc.perform(post("/api/ai/assistant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Any shoes available?\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void descriptionGeneratorAsCustomerReturns403() throws Exception {
        mockMvc.perform(post("/api/ai/product-description")
                        .header("X-User-Id", "5")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Shoes\",\"category\":\"Footwear\",\"features\":\"Mesh\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void descriptionGeneratorAsAdminReturns200() throws Exception {
        when(descriptionGeneratorService.generateDescription(any())).thenReturn(
                new ProductDescriptionResponse(
                        "Velocity Shoes", "Breathable mesh shoes", List.of("a", "b", "c", "d", "e"), false, "demo"));

        mockMvc.perform(post("/api/ai/product-description")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Shoes\",\"category\":\"Footwear\",\"features\":\"Mesh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags.length()").value(5));
    }
}

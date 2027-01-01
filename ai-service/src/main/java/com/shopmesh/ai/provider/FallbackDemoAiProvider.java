package com.shopmesh.ai.provider;

import com.shopmesh.ai.dto.AiDtos.SearchFilterDto;
import com.shopmesh.ai.service.CatalogQueryMatcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class FallbackDemoAiProvider {

    private static final Set<String> RAG_STOP_WORDS = Set.of(
            "what", "which", "where", "when", "who", "how", "is", "are", "the", "a", "an", "do",
            "you", "have", "any", "for", "in", "on", "of", "to", "with", "me", "tell", "about",
            "can", "price", "cost", "much", "does", "there", "please", "recommend", "suggest",
            "want", "need", "show", "give", "list", "find"
    );

    private final ObjectMapper objectMapper;
    private final CatalogQueryMatcher queryMatcher;

    public FallbackDemoAiProvider(ObjectMapper objectMapper) {
        this(objectMapper, new CatalogQueryMatcher());
    }

    @Autowired
    public FallbackDemoAiProvider(ObjectMapper objectMapper, CatalogQueryMatcher queryMatcher) {
        this.objectMapper = objectMapper;
        this.queryMatcher = queryMatcher;
    }

    public String generate(String systemPrompt, String userPrompt) {
        if (systemPrompt != null && systemPrompt.contains("TASK:PRODUCT_DESCRIPTION")) {
            return generateProductDescription(userPrompt);
        }
        if (systemPrompt != null && systemPrompt.contains("TASK:NATURAL_SEARCH")) {
            return generateSearchFilter(userPrompt);
        }
        return answerRagQuestion(userPrompt);
    }

    private String generateProductDescription(String userPrompt) {
        String name = extractLineValue(userPrompt, "Name:");
        String category = extractLineValue(userPrompt, "Category:");
        String features = extractLineValue(userPrompt, "Features:");

        String title = name.isBlank() ? "ShopMesh Featured Product" : name + " - " + category;
        String description = String.format(
                "%s crafted for everyday performance in the %s category. Key highlights: %s.",
                name.isBlank() ? "This product" : name,
                category.isBlank() ? "General" : category,
                features.isBlank() ? "durable quality and modern design" : features
        );

        List<String> tags = new ArrayList<>();
        if (!category.isBlank()) {
            tags.add(category.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", ""));
        }
        for (String token : (name + " " + features).toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.length() >= 3 && !tags.contains(token) && tags.size() < 5) {
                tags.add(token);
            }
        }
        while (tags.size() < 5) {
            tags.add("shopmesh" + (tags.size() + 1));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", title);
        result.put("description", description);
        result.put("tags", tags);
        return objectMapper.writeValueAsString(result);
    }

    private String generateSearchFilter(String userPrompt) {
        String query = extractLineValue(userPrompt, "Query:");
        if (query.isBlank()) {
            query = userPrompt == null ? "" : userPrompt;
        }
        SearchFilterDto extracted = queryMatcher.extractFilter(query);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("category", extracted.category());
        result.put("minPrice", extracted.minPrice());
        result.put("maxPrice", extracted.maxPrice());
        result.put("keywords", extracted.keywords());
        return objectMapper.writeValueAsString(result);
    }

    private String answerRagQuestion(String userPrompt) {
        if (userPrompt == null || userPrompt.isBlank()) {
            return "I don't know based on our current product catalog.";
        }
        String contextSection = "";
        String questionSection = userPrompt;
        int qIdx = userPrompt.indexOf("Question:");
        if (qIdx >= 0) {
            contextSection = userPrompt.substring(0, qIdx);
            questionSection = userPrompt.substring(qIdx + "Question:".length()).trim();
        }

        String detectedCategory = queryMatcher.detectCategory(questionSection.toLowerCase(Locale.ROOT));
        String[] blocks = contextSection.split("---");
        List<String> formattedItems = new ArrayList<>();
        List<String> qTokens = new ArrayList<>();
        for (String token : questionSection.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.length() >= 3 && !RAG_STOP_WORDS.contains(token)) {
                qTokens.add(token);
            }
        }

        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String lowerBlock = trimmed.toLowerCase(Locale.ROOT);
            if (!lowerBlock.contains("product id:") && !lowerBlock.contains("name:")) {
                continue;
            }
            boolean categoryHit = detectedCategory != null
                    && lowerBlock.contains(("category: " + detectedCategory).toLowerCase(Locale.ROOT));
            long hits = qTokens.stream().filter(t -> queryMatcher.textContainsOrFuzzy(lowerBlock, t)).count();
            boolean priceOrBrowse = questionSection.toLowerCase(Locale.ROOT)
                    .matches(".*\\b(under|below|above|over|cheap|cheaper|cheapest|budget|affordable|lowest|highest|expensive|all product|whole catalog|full catalog|all items)\\b.*");
            if (categoryHit || hits > 0 || priceOrBrowse) {
                formattedItems.add(formatCatalogBlock(trimmed));
            }
        }

        if (formattedItems.isEmpty()) {
            return "I don't know based on our current product catalog.";
        }
        return "Here " + (formattedItems.size() == 1 ? "is the matching product" : "are all " + formattedItems.size() + " matching products")
                + " in our catalog:\n" + String.join("\n", formattedItems);
    }

    private String formatCatalogBlock(String block) {
        String name = extractLineValue(block, "Name:");
        String category = extractLineValue(block, "Category:");
        String price = extractLineValue(block, "Price:");
        String stock = extractLineValue(block, "Stock:");
        if (name.isBlank()) {
            return "• " + block.replace("\n", " | ");
        }
        return String.format("• %s (%s) — ₹%s (%s in stock)", name, category, price, stock);
    }

    private String extractLineValue(String prompt, String prefix) {
        if (prompt == null) {
            return "";
        }
        for (String line : prompt.split("\\R")) {
            if (line.startsWith(prefix)) {
                return line.substring(prefix.length()).trim();
            }
        }
        return "";
    }
}

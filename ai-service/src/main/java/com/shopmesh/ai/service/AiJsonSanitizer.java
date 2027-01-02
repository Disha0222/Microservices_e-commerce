package com.shopmesh.ai.service;

import com.shopmesh.ai.dto.AiDtos.SearchFilterDto;
import com.shopmesh.ai.exception.InvalidAiOutputException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class AiJsonSanitizer {

    private static final Map<String, String> ALLOWED_CATEGORIES = Map.of(
            "footwear", "Footwear",
            "electronics", "Electronics",
            "accessories", "Accessories",
            "apparel", "Apparel",
            "home office", "Home Office",
            "wall decor", "Wall Decor",
            "decor", "Wall Decor",
            "home decor", "Wall Decor"
    );

    private static final BigDecimal MAX_PRICE_BOUND = new BigDecimal("1000000");

    private final ObjectMapper objectMapper;

    public AiJsonSanitizer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record ValidatedDescription(String title, String description, List<String> tags) {}

    public ValidatedDescription parseAndValidateDescription(String rawModelOutput) {
        JsonNode node = parseJsonObject(rawModelOutput);

        String title = textOrNull(node, "title");
        String description = textOrNull(node, "description");
        if (title == null || description == null) {
            throw new InvalidAiOutputException("AI response missing required title or description");
        }
        if (title.length() > 150) {
            title = title.substring(0, 150).trim();
        }
        if (description.length() > 2000) {
            description = description.substring(0, 2000).trim();
        }

        Set<String> cleanTags = new LinkedHashSet<>();
        JsonNode tagsNode = node.get("tags");
        if (tagsNode == null || !tagsNode.isArray()) {
            throw new InvalidAiOutputException("AI response must contain a tags array");
        }
        for (JsonNode tagNode : tagsNode) {
            if (!tagNode.isString()) {
                continue;
            }
            String sanitized = tagNode.asString().trim().toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9\\s-]", "")
                    .replaceAll("\\s+", "-");
            if (!sanitized.isBlank() && cleanTags.size() < 5) {
                cleanTags.add(sanitized.length() > 30 ? sanitized.substring(0, 30) : sanitized);
            }
        }
        if (cleanTags.size() < 5) {
            throw new InvalidAiOutputException("AI response must contain 5 valid tags");
        }

        return new ValidatedDescription(title, description, new ArrayList<>(cleanTags));
    }

    public SearchFilterDto parseAndValidateSearchFilter(String rawModelOutput) {
        JsonNode node = parseJsonObject(rawModelOutput);

        String rawCategory = textOrNull(node, "category");
        String allowListedCategory = rawCategory == null
                ? null
                : ALLOWED_CATEGORIES.get(rawCategory.trim().toLowerCase(Locale.ROOT));

        BigDecimal minPrice = clampPrice(decimalOrNull(node, "minPrice"));
        BigDecimal maxPrice = clampPrice(decimalOrNull(node, "maxPrice"));
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            minPrice = null;
        }

        List<String> safeKeywords = new ArrayList<>();
        JsonNode keywordsNode = node.get("keywords");
        if (keywordsNode != null && keywordsNode.isArray()) {
            for (JsonNode kwNode : keywordsNode) {
                if (!kwNode.isString()) {
                    continue;
                }
                String clean = kwNode.asString().replaceAll("[^a-zA-Z0-9\\s-]", "").trim();
                if (!clean.isBlank() && safeKeywords.size() < 5) {
                    safeKeywords.add(clean.length() > 40 ? clean.substring(0, 40) : clean);
                }
            }
        }

        return new SearchFilterDto(allowListedCategory, minPrice, maxPrice, safeKeywords);
    }

    private JsonNode parseJsonObject(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidAiOutputException("AI model returned empty output");
        }
        String cleaned = stripCodeFences(raw.trim());
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new InvalidAiOutputException("AI model did not return a JSON object");
        }
        String jsonSlice = cleaned.substring(start, end + 1);
        try {
            JsonNode node = objectMapper.readTree(jsonSlice);
            if (!node.isObject()) {
                throw new InvalidAiOutputException("AI model output is not a JSON object");
            }
            return node;
        } catch (InvalidAiOutputException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidAiOutputException("AI model returned malformed JSON");
        }
    }

    private String stripCodeFences(String text) {
        String s = text;
        if (s.startsWith("```")) {
            int firstNewline = s.indexOf('\n');
            if (firstNewline > 0) {
                s = s.substring(firstNewline + 1);
            }
            if (s.endsWith("```")) {
                s = s.substring(0, s.length() - 3);
            }
        }
        return s.trim();
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return null;
        }
        String trimmed = value.asString().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal decimalOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            if (value.isNumber()) {
                return value.decimalValue();
            }
            if (value.isString() && !value.asString().isBlank()) {
                return new BigDecimal(value.asString().trim());
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
        return null;
    }

    private BigDecimal clampPrice(BigDecimal price) {
        if (price == null) {
            return null;
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (price.compareTo(MAX_PRICE_BOUND) > 0) {
            return MAX_PRICE_BOUND;
        }
        return price;
    }
}

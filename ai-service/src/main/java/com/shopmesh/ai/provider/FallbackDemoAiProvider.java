package com.shopmesh.ai.provider;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class FallbackDemoAiProvider {

    private static final Set<String> SEARCH_STOP_WORDS = Set.of(
            "find", "show", "me", "looking", "for", "with", "under", "below", "less", "than",
            "above", "over", "more", "between", "and", "or", "the", "a", "an", "in", "price",
            "rs", "inr", "usd", "best", "good", "cheap", "budget", "buy", "want", "need", "around"
    );

    private static final Set<String> RAG_STOP_WORDS = Set.of(
            "what", "which", "where", "when", "who", "how", "is", "are", "the", "a", "an", "do",
            "you", "have", "any", "for", "in", "on", "of", "to", "with", "me", "tell", "about",
            "can", "price", "cost", "much", "does", "there", "please", "recommend", "suggest"
    );

    private static final Pattern UNDER_PRICE = Pattern.compile("(?:under|below|less than|upto|up to|max)\\s+(\\d+(?:\\.\\d+)?)");
    private static final Pattern ABOVE_PRICE = Pattern.compile("(?:above|over|more than|min|at least)\\s+(\\d+(?:\\.\\d+)?)");

    private final ObjectMapper objectMapper;

    public FallbackDemoAiProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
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
        String lower = query.toLowerCase(Locale.ROOT);

        String category = null;
        if (lower.contains("shoe") || lower.contains("sneaker") || lower.contains("footwear") || lower.contains("running")) {
            category = "Footwear";
        } else if (lower.contains("headphone") || lower.contains("keyboard") || lower.contains("watch") || lower.contains("electronic")) {
            category = "Electronics";
        } else if (lower.contains("backpack") || lower.contains("bottle") || lower.contains("flask") || lower.contains("accessory")) {
            category = "Accessories";
        } else if (lower.contains("jacket") || lower.contains("shirt") || lower.contains("tee") || lower.contains("apparel")) {
            category = "Apparel";
        } else if (lower.contains("stand") || lower.contains("desk") || lower.contains("office")) {
            category = "Home Office";
        }

        BigDecimal maxPrice = null;
        Matcher underMatcher = UNDER_PRICE.matcher(lower);
        if (underMatcher.find()) {
            maxPrice = new BigDecimal(underMatcher.group(1));
        }

        BigDecimal minPrice = null;
        Matcher aboveMatcher = ABOVE_PRICE.matcher(lower);
        if (aboveMatcher.find()) {
            minPrice = new BigDecimal(aboveMatcher.group(1));
        }

        List<String> keywords = new ArrayList<>();
        String cleaned = lower.replaceAll("(?:under|below|less than|upto|up to|max|above|over|more than|min|at least)\\s+\\d+(?:\\.\\d+)?", " ");
        for (String token : cleaned.split("[^a-z0-9]+")) {
            if (token.length() >= 2 && !SEARCH_STOP_WORDS.contains(token) && keywords.size() < 5) {
                keywords.add(token);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("category", category);
        result.put("minPrice", minPrice);
        result.put("maxPrice", maxPrice);
        result.put("keywords", keywords);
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

        List<String> qTokens = new ArrayList<>();
        for (String token : questionSection.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.length() >= 3 && !RAG_STOP_WORDS.contains(token)) {
                qTokens.add(token);
            }
        }
        if (qTokens.isEmpty()) {
            return "I don't know based on our current product catalog.";
        }

        String[] blocks = contextSection.split("---");
        List<String> matchingLines = new ArrayList<>();
        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String lowerBlock = trimmed.toLowerCase(Locale.ROOT);
            long hits = qTokens.stream().filter(lowerBlock::contains).count();
            if (hits > 0) {
                matchingLines.add(trimmed.replace("\n", " | "));
            }
        }

        if (matchingLines.isEmpty()) {
            return "I don't know based on our current product catalog.";
        }
        return "Based on our ShopMesh catalog: " + String.join("; ", matchingLines.stream().limit(3).toList());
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

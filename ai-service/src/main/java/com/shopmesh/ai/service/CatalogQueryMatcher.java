package com.shopmesh.ai.service;

import com.shopmesh.ai.dto.AiDtos.ProductSummaryDto;
import com.shopmesh.ai.dto.AiDtos.SearchFilterDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class CatalogQueryMatcher {

    private static final Pattern UNDER_PRICE = Pattern.compile("(?:under|below|less than|upto|up to|max|within)\\s+(\\d+(?:\\.\\d+)?)");
    private static final Pattern ABOVE_PRICE = Pattern.compile("(?:above|over|more than|min|at least)\\s+(\\d+(?:\\.\\d+)?)");
    private static final Pattern PRICE_CLAUSE = Pattern.compile("(?:under|below|less than|upto|up to|max|within|above|over|more than|min|at least)\\s+\\d+(?:\\.\\d+)?");

    private static final Map<String, Set<String>> CATEGORY_SYNONYMS = new LinkedHashMap<>();

    static {
        CATEGORY_SYNONYMS.put("Footwear", Set.of(
                "shoe", "shoes", "sneaker", "sneakers", "footwear", "boot", "boots",
                "trainer", "trainers", "kicks", "runner", "runners"
        ));
        CATEGORY_SYNONYMS.put("Electronics", Set.of(
                "headphone", "headphones", "earphone", "earphones", "earbud", "earbuds",
                "keyboard", "keyboards", "watch", "watches", "smartwatch", "smartwatches",
                "laptop", "laptops", "electronic", "electronics", "gadget", "gadgets"
        ));
        CATEGORY_SYNONYMS.put("Accessories", Set.of(
                "backpack", "backpacks", "bag", "bags", "pack", "bottle", "bottles",
                "flask", "flasks", "accessory", "accessories"
        ));
        CATEGORY_SYNONYMS.put("Apparel", Set.of(
                "jacket", "jackets", "shirt", "shirts", "tee", "tees", "tshirt", "tshirts",
                "apparel", "cloth", "clothes", "clothing", "hoodie", "hoodies"
        ));
        CATEGORY_SYNONYMS.put("Home Office", Set.of(
                "stand", "stands", "desk", "desks", "riser", "office", "ergonomic"
        ));
    }

    private static final Set<String> BROAD_CATEGORY_WORDS = Set.of(
            "shoe", "shoes", "sneaker", "sneakers", "footwear",
            "electronic", "electronics", "gadget", "gadgets",
            "accessory", "accessories", "apparel", "cloth", "clothes", "clothing",
            "office", "home"
    );

    private static final Set<String> QUERY_STOP_WORDS = Set.of(
            "what", "which", "where", "when", "who", "how", "is", "are", "was", "were",
            "the", "a", "an", "do", "does", "did", "you", "have", "got", "any", "some",
            "for", "in", "on", "of", "to", "with", "me", "my", "tell", "about", "can",
            "could", "would", "should", "price", "cost", "much", "there", "please",
            "recommend", "suggest", "find", "show", "give", "list", "all", "every",
            "looking", "want", "need", "buy", "order", "options", "available",
            "product", "products", "item", "items", "best", "good", "cheap", "budget",
            "around", "between", "and", "or", "rs", "inr", "usd", "under", "below",
            "less", "than", "above", "over", "more", "min", "max", "upto", "within"
    );

    public SearchFilterDto extractFilter(String query) {
        String lower = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        String category = detectCategory(lower);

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

        List<String> keywords = extractKeywords(lower, false);
        return new SearchFilterDto(category, minPrice, maxPrice, keywords);
    }

    public List<ProductSummaryDto> matchProducts(String question, List<ProductSummaryDto> catalog) {
        if (question == null || question.isBlank() || catalog == null || catalog.isEmpty()) {
            return List.of();
        }
        String lower = question.toLowerCase(Locale.ROOT).trim();
        SearchFilterDto filter = extractFilter(lower);
        List<String> specificKeywords = extractKeywords(lower, true);

        List<ProductSummaryDto> activeCatalog = catalog.stream()
                .filter(ProductSummaryDto::active)
                .toList();

        if (filter.category() != null) {
            List<ProductSummaryDto> categoryHits = activeCatalog.stream()
                    .filter(p -> matchesCategoryOrSynonym(p, filter.category()))
                    .filter(p -> matchesPrice(p, filter.minPrice(), filter.maxPrice()))
                    .toList();

            if (!categoryHits.isEmpty()) {
                List<String> detailTerms = specificKeywords.stream()
                        .filter(t -> !BROAD_CATEGORY_WORDS.contains(t))
                        .toList();
                if (detailTerms.isEmpty()) {
                    return categoryHits;
                }
                List<ProductSummaryDto> refined = categoryHits.stream()
                        .filter(p -> matchesKeywords(p, detailTerms))
                        .toList();
                if (!refined.isEmpty()) {
                    return refined;
                }
                // User asked e.g. for "shoes" or "sport shoes" where broad category fits cleanly.
                boolean mentionsBroadWord = specificKeywords.stream().anyMatch(BROAD_CATEGORY_WORDS::contains);
                if (mentionsBroadWord) {
                    return categoryHits;
                }
            }
        }

        if (!specificKeywords.isEmpty()) {
            List<ScoredProduct> scored = new ArrayList<>();
            for (ProductSummaryDto product : activeCatalog) {
                if (!matchesPrice(product, filter.minPrice(), filter.maxPrice())) {
                    continue;
                }
                int score = scoreProduct(product, specificKeywords);
                if (score > 0) {
                    scored.add(new ScoredProduct(product, score));
                }
            }
            if (!scored.isEmpty()) {
                scored.sort(Comparator.comparingInt(ScoredProduct::score).reversed()
                        .thenComparing(s -> s.product().id()));
                return scored.stream().map(ScoredProduct::product).toList();
            }
        }

        if (isExplicitBrowseAllQuery(lower)) {
            return activeCatalog.stream()
                    .filter(p -> matchesPrice(p, filter.minPrice(), filter.maxPrice()))
                    .toList();
        }

        return List.of();
    }

    public String detectCategory(String lowerQuery) {
        if (lowerQuery == null || lowerQuery.isBlank()) {
            return null;
        }
        for (Map.Entry<String, Set<String>> entry : CATEGORY_SYNONYMS.entrySet()) {
            for (String keyword : entry.getValue()) {
                if (containsWordOrStem(lowerQuery, keyword)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    public boolean matchesAnyKeyword(ProductSummaryDto p, List<String> keywords) {
        String text = searchableText(p);
        long matches = keywords.stream()
                .map(k -> normalizeToken(k.toLowerCase(Locale.ROOT)))
                .filter(k -> !k.isBlank() && text.contains(k))
                .count();
        return matches >= Math.max(1, keywords.size() - 1);
    }

    private boolean matchesCategoryOrSynonym(ProductSummaryDto p, String category) {
        if (p.category() != null && p.category().equalsIgnoreCase(category)) {
            return true;
        }
        Set<String> synonyms = CATEGORY_SYNONYMS.getOrDefault(category, Set.of());
        String text = searchableText(p);
        return synonyms.stream().anyMatch(text::contains);
    }

    private boolean matchesPrice(ProductSummaryDto p, BigDecimal minPrice, BigDecimal maxPrice) {
        if (p.price() == null) {
            return true;
        }
        if (minPrice != null && p.price().compareTo(minPrice) < 0) {
            return false;
        }
        if (maxPrice != null && p.price().compareTo(maxPrice) > 0) {
            return false;
        }
        return true;
    }

    private boolean matchesKeywords(ProductSummaryDto p, List<String> terms) {
        String text = searchableText(p);
        return terms.stream().anyMatch(t -> text.contains(t));
    }

    private int scoreProduct(ProductSummaryDto p, List<String> terms) {
        String name = (p.name() == null ? "" : p.name()).toLowerCase(Locale.ROOT);
        String text = searchableText(p);
        int score = 0;
        for (String term : terms) {
            if (name.contains(term)) {
                score += 3;
            } else if (text.contains(term)) {
                score += 1;
            }
        }
        return score;
    }

    private List<String> extractKeywords(String lowerQuery, boolean normalizePlurals) {
        String cleaned = PRICE_CLAUSE.matcher(lowerQuery).replaceAll(" ");
        Set<String> tokens = new LinkedHashSet<>();
        for (String raw : cleaned.split("[^a-z0-9]+")) {
            if (raw.length() < 2 || QUERY_STOP_WORDS.contains(raw)) {
                continue;
            }
            String token = normalizePlurals ? normalizeToken(raw) : raw;
            if (token.length() >= 2 && !QUERY_STOP_WORDS.contains(token)) {
                tokens.add(token);
            }
        }
        return new ArrayList<>(tokens);
    }

    private String normalizeToken(String token) {
        if (token.endsWith("ies") && token.length() > 4) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.endsWith("es") && token.length() > 4 && !token.endsWith("shoes")) {
            return token.substring(0, token.length() - 2);
        }
        if (token.endsWith("s") && token.length() > 3 && !token.endsWith("ss")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private boolean containsWordOrStem(String text, String keyword) {
        Pattern p = Pattern.compile("\\b" + Pattern.quote(keyword) + "\\b");
        return p.matcher(text).find();
    }

    private boolean isExplicitBrowseAllQuery(String lower) {
        return lower.contains("all product")
                || lower.contains("whole catalog")
                || lower.contains("full catalog")
                || lower.contains("entire catalog")
                || lower.contains("what do you sell")
                || lower.contains("everything you have");
    }

    private String searchableText(ProductSummaryDto p) {
        return ((p.name() == null ? "" : p.name()) + " "
                + (p.category() == null ? "" : p.category()) + " "
                + (p.description() == null ? "" : p.description())).toLowerCase(Locale.ROOT);
    }

    private record ScoredProduct(ProductSummaryDto product, int score) {}
}

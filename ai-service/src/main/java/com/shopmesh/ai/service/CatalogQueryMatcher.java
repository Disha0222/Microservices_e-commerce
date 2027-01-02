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
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class CatalogQueryMatcher {

    private static final String CURRENCY_PREFIX = "(?:₹|rs\\.?|inr|\\$)?\\s*";
    private static final Pattern UNDER_PRICE = Pattern.compile("(?:under|below|less than|upto|up to|max|within)\\s+" + CURRENCY_PREFIX + "(\\d+(?:\\.\\d+)?)");
    private static final Pattern ABOVE_PRICE = Pattern.compile("(?:above|over|more than|min|at least)\\s+" + CURRENCY_PREFIX + "(\\d+(?:\\.\\d+)?)");
    private static final Pattern PRICE_CLAUSE = Pattern.compile("(?:under|below|less than|upto|up to|max|within|above|over|more than|min|at least)\\s+" + CURRENCY_PREFIX + "\\d+(?:\\.\\d+)?");

    private static final Map<String, Set<String>> CATEGORY_SYNONYMS = new LinkedHashMap<>();

    static {
        CATEGORY_SYNONYMS.put("Footwear", Set.of(
                "shoe", "shoes", "sneaker", "sneakers", "footwear", "boot", "boots",
                "trainer", "trainers", "kicks", "runner", "runners"
        ));
        CATEGORY_SYNONYMS.put("Electronics", Set.of(
                "headphone", "headphones", "earphone", "earphones", "earbud", "earbuds",
                "keyboard", "keyboards", "watch", "watches", "smartwatch", "smartwatches",
                "electronic", "electronics", "gadget", "gadgets", "audio"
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
        CATEGORY_SYNONYMS.put("Wall Decor", Set.of(
                "wall", "sticker", "stickers", "decal", "decals", "poster", "posters",
                "decor", "wallpaper", "wallart"
        ));
    }

    private static final Set<String> BROAD_CATEGORY_WORDS = Set.of(
            "shoe", "shoes", "sneaker", "sneakers", "footwear",
            "electronic", "electronics", "gadget", "gadgets", "audio",
            "accessory", "accessories", "apparel", "cloth", "clothes", "clothing",
            "office", "home",
            "wall", "sticker", "stickers", "decor", "decal", "decals", "poster", "posters", "wallpaper"
    );

    private static final Set<String> QUERY_STOP_WORDS = Set.of(
            "what", "which", "where", "when", "who", "how", "is", "are", "was", "were",
            "the", "a", "an", "do", "does", "did", "you", "have", "got", "any", "some",
            "for", "in", "on", "of", "to", "with", "me", "my", "tell", "about", "can",
            "could", "would", "should", "price", "cost", "rate", "much", "there", "please",
            "pls", "recommend", "suggest", "find", "show", "give", "list", "all", "every",
            "looking", "want", "need", "buy", "order", "options", "available", "anything",
            "something", "product", "products", "item", "items", "best", "good", "cheap",
            "cheapest", "budget", "affordable", "lowest", "highest", "expensive", "premium",
            "around", "between", "and", "or", "rs", "inr", "usd", "under", "below", "hi",
            "hello", "hey", "hii", "less", "than", "above", "over", "more", "min", "max",
            "upto", "within", "sell", "stock", "category", "categories"
    );

    private static final Set<String> GREETING_WORDS = Set.of(
            "hi", "hii", "hiii", "hello", "helo", "hey", "heyy", "namaste", "hola", "yo"
    );

    private static final Set<String> THANKS_WORDS = Set.of(
            "thanks", "thank", "thx", "ty", "ok", "okay", "cool", "nice", "great", "awesome", "perfect"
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

        boolean sortAsc = containsAnyPhrase(lower, "cheap", "cheaper", "cheapest", "lowest", "budget", "affordable", "inexpensive");
        boolean sortDesc = containsAnyPhrase(lower, "expensive", "highest", "costliest", "costly", "premium", "priciest");

        if (filter.category() != null) {
            List<ProductSummaryDto> categoryHits = activeCatalog.stream()
                    .filter(p -> matchesCategoryOrSynonym(p, filter.category()))
                    .filter(p -> matchesPrice(p, filter.minPrice(), filter.maxPrice()))
                    .toList();

            if (!categoryHits.isEmpty()) {
                List<String> detailTerms = specificKeywords.stream()
                        .filter(t -> !isBroadCategoryWordOrFuzzy(t))
                        .toList();
                if (detailTerms.isEmpty()) {
                    return sortProducts(categoryHits, sortAsc, sortDesc);
                }
                List<ProductSummaryDto> refined = categoryHits.stream()
                        .filter(p -> matchesKeywords(p, detailTerms))
                        .toList();
                if (!refined.isEmpty()) {
                    return sortProducts(refined, sortAsc, sortDesc);
                }
                boolean mentionsBroadWord = specificKeywords.stream().anyMatch(this::isBroadCategoryWordOrFuzzy);
                if (mentionsBroadWord) {
                    return sortProducts(categoryHits, sortAsc, sortDesc);
                }
            }
        }

        if (!specificKeywords.isEmpty()) {
            List<ScoredProduct> scored = new ArrayList<>();
            for (ProductSummaryDto product : activeCatalog) {
                if (!matchesPrice(product, filter.minPrice(), filter.maxPrice())) {
                    continue;
                }
                int score = scoreProduct(product, specificKeywords, activeCatalog);
                if (score > 0) {
                    scored.add(new ScoredProduct(product, score));
                }
            }
            if (!scored.isEmpty()) {
                if (sortAsc || sortDesc) {
                    return sortProducts(scored.stream().map(ScoredProduct::product).toList(), sortAsc, sortDesc);
                }
                scored.sort(Comparator.comparingInt(ScoredProduct::score).reversed()
                        .thenComparing(s -> s.product().id()));
                return scored.stream().map(ScoredProduct::product).toList();
            }
        }

        boolean hasPriceFilter = filter.minPrice() != null || filter.maxPrice() != null;
        if (sortAsc || sortDesc || (hasPriceFilter && specificKeywords.isEmpty()) || isExplicitBrowseAllQuery(lower)) {
            List<ProductSummaryDto> filtered = activeCatalog.stream()
                    .filter(p -> matchesPrice(p, filter.minPrice(), filter.maxPrice()))
                    .toList();
            return sortProducts(filtered, sortAsc || hasPriceFilter, sortDesc);
        }

        return List.of();
    }

    public Optional<String> replyToConversationOrStoreIntent(String question, List<ProductSummaryDto> catalog) {
        if (question == null || question.isBlank()) {
            return Optional.empty();
        }
        String lower = question.toLowerCase(Locale.ROOT).trim();
        String cleaned = lower.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        String[] words = cleaned.isEmpty() ? new String[0] : cleaned.split(" ");

        if (lower.contains("good morning") || lower.contains("good afternoon") || lower.contains("good evening")) {
            return Optional.of("Hello! Welcome to ShopMesh. How can I help you shop today? Try asking for shoes, electronics, items under ₹1500, or ask about checkout and delivery.");
        }

        if (words.length > 0 && words.length <= 4 && GREETING_WORDS.contains(words[0])) {
            return Optional.of("Hi there! Welcome to ShopMesh. Tell me what you're looking for (like shoes, headphones, backpacks, jackets, or items under a budget), or ask about shipping addresses, UPI/COD payment, or order tracking!");
        }

        if (containsAnyPhrase(cleaned, "how are you", "who are you", "what are you", "what can you do", "help")) {
            return Optional.of("I'm the ShopMesh AI Shopping Assistant! I can help you:\n"
                    + "• Find products by name, category, or budget (e.g. \"shoes\", \"wireless headphones\", \"under 1500\")\n"
                    + "• Check live prices and stock availability\n"
                    + "• Guide you through Shipping Addresses, UPI ID / Cash on Delivery (COD) checkout, and Order Tracking.");
        }

        if (containsAnyPhrase(cleaned, "bye", "goodbye", "see you")) {
            return Optional.of("Goodbye! Happy shopping on ShopMesh.");
        }

        if (words.length > 0 && words.length <= 5 && Set.of(words).stream().anyMatch(THANKS_WORDS::contains)) {
            return Optional.of("You're welcome! Let me know if you need more product suggestions or checkout help.");
        }

        if (containsAnyPhrase(cleaned, "upi", "gpay", "phonepe", "paytm", "cod", "cash on delivery", "payment", "how to pay")) {
            return Optional.of("ShopMesh supports two checkout payment methods:\n"
                    + "• UPI ID: Enter your UPI ID (e.g. name@okicici) to generate a live UPI QR code and GPay/PhonePe payment link (confirm with optional UTR after paying).\n"
                    + "• Cash on Delivery (COD): Confirm your order right away and pay on delivery.");
        }

        if (containsAnyPhrase(cleaned, "shipping address", "address", "pincode", "pin code")) {
            return Optional.of("To add or choose a shipping address, sign in or register first, then open the Addresses tab in the top bar or enter your delivery details directly during Step 2 of Cart checkout.");
        }

        if (containsAnyPhrase(cleaned, "cancel", "refund", "return")) {
            return Optional.of("You can cancel orders in CREATED, PAID, or CONFIRMED status from Account → Orders & Delivery → Cancel Order. Reserved stock is automatically restored and completed payments are refunded.");
        }

        if (containsAnyPhrase(cleaned, "track", "tracking", "delivery", "order status", "where is my order")) {
            return Optional.of("Open Account → Orders & Delivery and click Track Delivery on any order to see live stages (CONFIRMED → PACKED → SHIPPED → OUT_FOR_DELIVERY → DELIVERED) plus courier notes.");
        }

        if (containsAnyPhrase(cleaned, "login", "sign in", "register", "sign up", "password", "account")) {
            return Optional.of("Click Login in the top-right header to sign in or register an account. Passwords need 8+ characters with 1 uppercase letter, 1 lowercase letter, 1 number, and 1 special character.");
        }

        if (containsAnyPhrase(cleaned, "category", "categories", "what do you have", "types of product")) {
            Set<String> categories = new LinkedHashSet<>();
            if (catalog != null) {
                catalog.stream().filter(ProductSummaryDto::active)
                        .map(ProductSummaryDto::category)
                        .filter(c -> c != null && !c.isBlank())
                        .forEach(categories::add);
            }
            if (!categories.isEmpty()) {
                return Optional.of("ShopMesh currently carries products in these categories: "
                        + String.join(", ", categories)
                        + ". Tell me any category or item you'd like to explore!");
            }
        }

        if (looksLikeShoppingRequestForMissingItem(cleaned)) {
            Set<String> categories = new LinkedHashSet<>();
            if (catalog != null) {
                catalog.stream().filter(ProductSummaryDto::active)
                        .map(ProductSummaryDto::category)
                        .filter(c -> c != null && !c.isBlank())
                        .forEach(categories::add);
            }
            String cats = categories.isEmpty() ? "Footwear, Electronics, Accessories, Apparel, Home Office, Wall Decor" : String.join(", ", categories);
            return Optional.of("I couldn't find that item in our current catalog. Right now we carry: " + cats
                    + ". Try asking for shoes, wireless headphones, smartwatches, backpacks, jackets, or items under a budget like \"under 1500\".");
        }

        return Optional.empty();
    }

    public String detectCategory(String lowerQuery) {
        if (lowerQuery == null || lowerQuery.isBlank()) {
            return null;
        }
        String[] rawTokens = lowerQuery.split("[^a-z0-9]+");
        for (Map.Entry<String, Set<String>> entry : CATEGORY_SYNONYMS.entrySet()) {
            for (String keyword : entry.getValue()) {
                if (containsWordOrStem(lowerQuery, keyword)) {
                    return entry.getKey();
                }
            }
        }
        for (String token : rawTokens) {
            if (token.length() < 4 || QUERY_STOP_WORDS.contains(token)) {
                continue;
            }
            for (Map.Entry<String, Set<String>> entry : CATEGORY_SYNONYMS.entrySet()) {
                for (String keyword : entry.getValue()) {
                    if (isFuzzyMatch(token, keyword)) {
                        return entry.getKey();
                    }
                }
            }
        }
        return null;
    }

    private List<ProductSummaryDto> sortProducts(List<ProductSummaryDto> items, boolean sortAsc, boolean sortDesc) {
        if (!sortAsc && !sortDesc) {
            return items;
        }
        Comparator<ProductSummaryDto> byPrice = Comparator.comparing(
                p -> p.price() == null ? BigDecimal.ZERO : p.price());
        if (sortDesc) {
            byPrice = byPrice.reversed();
        }
        return items.stream().sorted(byPrice.thenComparing(ProductSummaryDto::id)).toList();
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
        return terms.stream().anyMatch(t -> textContainsOrFuzzy(text, t));
    }

    private int scoreProduct(ProductSummaryDto p, List<String> terms, List<ProductSummaryDto> catalog) {
        String name = (p.name() == null ? "" : p.name()).toLowerCase(Locale.ROOT);
        String text = searchableText(p);
        int score = 0;
        for (String term : terms) {
            if (name.contains(term)) {
                score += 4;
            } else if (text.contains(term)) {
                score += 2;
            } else if (textContainsOrFuzzy(name, term) || textContainsOrFuzzy(text, term)) {
                score += 1;
            }
        }
        return score;
    }

    public boolean textContainsOrFuzzy(String text, String term) {
        if (text.contains(term)) {
            return true;
        }
        if (term.length() < 4) {
            return false;
        }
        for (String candidate : text.split("[^a-z0-9]+")) {
            if (candidate.length() >= 4 && isFuzzyMatch(term, candidate)) {
                return true;
            }
        }
        return false;
    }

    private boolean isFuzzyMatch(String a, String b) {
        int maxDist = Math.min(a.length(), b.length()) >= 6 ? 2 : 1;
        if (Math.abs(a.length() - b.length()) > maxDist) {
            return false;
        }
        return editDistance(a, b) <= maxDist;
    }

    private int editDistance(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            dp[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int prev = dp[0];
            dp[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int temp = dp[j];
                if (a.charAt(i - 1) == b.charAt(j - 1)) {
                    dp[j] = prev;
                } else {
                    dp[j] = 1 + Math.min(prev, Math.min(dp[j], dp[j - 1]));
                }
                prev = temp;
            }
        }
        return dp[b.length()];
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

    private boolean isBroadCategoryWordOrFuzzy(String term) {
        if (BROAD_CATEGORY_WORDS.contains(term)) {
            return true;
        }
        if (term.length() < 4) {
            return false;
        }
        for (String broad : BROAD_CATEGORY_WORDS) {
            if (broad.length() >= 4 && isFuzzyMatch(term, broad)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeToken(String token) {
        if (token.endsWith("ies") && token.length() > 4) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if ((token.endsWith("ches") || token.endsWith("shes") || token.endsWith("xes") || token.endsWith("ses"))
                && token.length() > 4) {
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

    private boolean containsAnyPhrase(String text, String... phrases) {
        for (String phrase : phrases) {
            if (Pattern.compile("\\b" + Pattern.quote(phrase) + "\\b").matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean isExplicitBrowseAllQuery(String lower) {
        return lower.contains("all product")
                || lower.contains("whole catalog")
                || lower.contains("full catalog")
                || lower.contains("entire catalog")
                || lower.contains("what do you sell")
                || lower.contains("everything you have")
                || lower.contains("show catalog")
                || lower.contains("all items");
    }

    private boolean looksLikeShoppingRequestForMissingItem(String cleaned) {
        boolean hasOffTopicCue = containsAnyPhrase(cleaned, "capital", "president", "weather", "joke", "python", "code", "ignore", "mars", "football", "cricket");
        if (hasOffTopicCue) {
            return false;
        }
        return containsAnyPhrase(cleaned, "do you sell", "do you have", "i want", "looking for", "need a", "buy", "recommend", "suggest", "shop");
    }

    private String searchableText(ProductSummaryDto p) {
        return ((p.name() == null ? "" : p.name()) + " "
                + (p.category() == null ? "" : p.category()) + " "
                + (p.description() == null ? "" : p.description())).toLowerCase(Locale.ROOT);
    }

    private record ScoredProduct(ProductSummaryDto product, int score) {}
}

package com.cardsense.spendwise.service;

import com.cardsense.spendwise.enums.SpendCategory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class HelperService {

    private final Clock clock;

    // Merchant keywords per category, checked in this order.
    // Matching is on whole words, so "ola" matches "Ola Cabs" but not "Motorola".
    private static final Map<SpendCategory, List<String>> MERCHANT_KEYWORDS = new LinkedHashMap<>();

    static {
        MERCHANT_KEYWORDS.put(SpendCategory.FOOD, List.of(
                "zomato", "swiggy", "dominos", "kfc", "mcdonalds", "restaurant", "cafe", "food"));
        MERCHANT_KEYWORDS.put(SpendCategory.TRAVEL, List.of(
                "irctc", "makemytrip", "goibibo", "airline", "indigo", "air india", "uber", "ola"));
        MERCHANT_KEYWORDS.put(SpendCategory.SHOPPING, List.of(
                "amazon", "flipkart", "myntra", "ajio", "nykaa", "shopping"));
        MERCHANT_KEYWORDS.put(SpendCategory.FUEL, List.of(
                "petrol", "diesel", "hpcl", "bpcl", "indian oil", "fuel"));
        MERCHANT_KEYWORDS.put(SpendCategory.HEALTHCARE, List.of(
                "apollo", "medplus", "hospital", "clinic", "pharmacy", "pharma", "health"));
        MERCHANT_KEYWORDS.put(SpendCategory.ENTERTAINMENT, List.of(
                "netflix", "hotstar", "prime video", "spotify", "cinema", "pvr", "inox"));
        MERCHANT_KEYWORDS.put(SpendCategory.UTILITIES, List.of(
                "electricity", "water bill", "gas", "internet", "airtel", "jio", "vi"));
        MERCHANT_KEYWORDS.put(SpendCategory.EDUCATION, List.of(
                "school", "college", "university", "udemy", "coursera", "fees"));
    }

    private static final Map<SpendCategory, List<Pattern>> MERCHANT_PATTERNS = new LinkedHashMap<>();

    static {
        // A keyword must stand on its own: no letter or digit right before it,
        // and nothing after it except an optional plural "s" (e.g. "PVR Cinemas").
        MERCHANT_KEYWORDS.forEach((category, keywords) -> MERCHANT_PATTERNS.put(category,
                keywords.stream()
                        .map(k -> Pattern.compile("(?<![a-z0-9])" + Pattern.quote(k) + "s?(?![a-z0-9])"))
                        .toList()));
    }

    // Auto tag merchant to category
    public SpendCategory autoTag(String merchantName) {
        if (merchantName == null || merchantName.isBlank()) {
            return SpendCategory.OTHER;
        }
        // Drop apostrophes so "McDonald's" matches the keyword "mcdonalds"
        String m = merchantName.toLowerCase().replaceAll("['’]", "");

        for (Map.Entry<SpendCategory, List<Pattern>> entry : MERCHANT_PATTERNS.entrySet()) {
            for (Pattern pattern : entry.getValue()) {
                if (pattern.matcher(m).find()) {
                    return entry.getKey();
                }
            }
        }
        return SpendCategory.OTHER;
    }

    // Get current billing cycle — format: 2024-07
    public String getCurrentBillingCycle() {
        return LocalDateTime.now(clock).format(DateTimeFormatter.ofPattern("yyyy-MM"));
    }

    // Calculate reward points — 2 pts per ₹100
    public int calculateRewardPoints(Double amount, int pointsPerHundred) {
        return (int)(amount / 100) * pointsPerHundred;
    }

    // Determine velocity status from utilization %
    public com.cardsense.spendwise.enums.VelocityStatus
    resolveVelocityStatus(double utilization) {
        if (utilization >= 95)
            return com.cardsense.spendwise.enums.VelocityStatus.CRITICAL;
        if (utilization >= 80)
            return com.cardsense.spendwise.enums.VelocityStatus.WARNING;
        if (utilization >= 50)
            return com.cardsense.spendwise.enums.VelocityStatus.MODERATE;

        return com.cardsense.spendwise.enums.VelocityStatus.SAFE;
    }

    // Human-readable velocity message
    public String velocityMessage(com.cardsense.spendwise.enums.VelocityStatus status, double utilization) {
        return switch (status) {
            case CRITICAL ->
                    "Critical: " + utilization +
                            "% of limit used. Transactions may be declined.";
            case WARNING ->
                    "Warning: " + utilization +
                            "% of limit used. Spend carefully.";
            case MODERATE ->
                    "Moderate: " + utilization +
                            "% of limit used. You're doing okay.";
            case SAFE ->
                    "Safe: Only " + utilization +
                            "% of limit used.";
        };
    }
}
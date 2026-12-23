package com.cardsense.spendwise.service;

import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.VelocityStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class HelperServiceTest {

    // A clock stopped at 31 July 2026, so date tests give the same answer every day
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-31T10:00:00Z"), ZoneOffset.UTC);

    private final HelperService helperService = new HelperService(clock);

    // ---------- Merchant categories ----------

    @Test
    void knownMerchantGetsItsCategory() {
        // Arrange
        String merchant = "Zomato";

        // Act
        SpendCategory category = helperService.autoTag(merchant);

        // Assert
        assertThat(category).isEqualTo(SpendCategory.FOOD);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "Swiggy Instamart,   FOOD",
            "Ola Cabs,           TRAVEL",
            "Flipkart,           SHOPPING",
            "Indian Oil,         FUEL",
            "Apollo Pharmacy,    HEALTHCARE",
            "Netflix,            ENTERTAINMENT",
            "Airtel Postpaid,    UTILITIES",
            "Udemy,              EDUCATION",
            "Croma Electronics,  OTHER"
    })
    void everyCategoryCanBeRecognised(String merchant, SpendCategory expected) {
        assertThat(helperService.autoTag(merchant)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zomato", "ZOMATO", "ZoMaTo", "Zomato-Order", "Payment to Zomato"})
    void upperCaseAndSurroundingTextDoNotMatter(String merchant) {
        assertThat(helperService.autoTag(merchant)).isEqualTo(SpendCategory.FOOD);
    }

    @ParameterizedTest(name = "{0} is not mistaken for \"{1}\"")
    @CsvSource({
            "Motorola Store,   ola",
            "Movie Rental,     vi",
            "Gaslight Books,   gas",
            "Seafoods4U,       food"
    })
    void keywordInsideAnotherWordIsIgnored(String merchant, String hiddenKeyword) {
        assertThat(merchant.toLowerCase()).contains(hiddenKeyword);
        assertThat(helperService.autoTag(merchant)).isEqualTo(SpendCategory.OTHER);
    }

    @Test
    void pluralKeywordStillMatches() {
        assertThat(helperService.autoTag("City Cinemas")).isEqualTo(SpendCategory.ENTERTAINMENT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"McDonald's", "McDonald’s", "Domino's Pizza"})
    void apostropheInTheNameDoesNotMatter(String merchant) {
        assertThat(helperService.autoTag(merchant)).isEqualTo(SpendCategory.FOOD);
    }

    @Test
    void firstMatchingCategoryWins() {
        // "amazon" is SHOPPING and "prime video" is ENTERTAINMENT; SHOPPING is checked first
        assertThat(helperService.autoTag("Amazon Prime Video")).isEqualTo(SpendCategory.SHOPPING);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void missingMerchantNameIsOther(String merchant) {
        assertThat(helperService.autoTag(merchant)).isEqualTo(SpendCategory.OTHER);
    }

    // ---------- Reward points ----------

    @ParameterizedTest(name = "Rs {0} at {1} per 100 -> {2} points")
    @CsvSource({
            "99.99,   2,  0",
            "100,     2,  2",
            "199.99,  2,  2",
            "200,     2,  4",
            "8500,    2,  170",
            "200,     3,  6"
    })
    void pointsAreEarnedOnlyForEachFullHundred(double amount, int pointsPerHundred, int expected) {
        assertThat(helperService.calculateRewardPoints(amount, pointsPerHundred)).isEqualTo(expected);
    }

    // ---------- Spend velocity ----------

    @ParameterizedTest(name = "{0}% used -> {1}")
    @CsvSource({
            "0,      SAFE",
            "49.99,  SAFE",
            "50,     MODERATE",
            "79.99,  MODERATE",
            "80,     WARNING",
            "94.99,  WARNING",
            "95,     CRITICAL",
            "100,    CRITICAL"
    })
    void velocityStatusChangesExactlyAtEachThreshold(double utilization, VelocityStatus expected) {
        assertThat(helperService.resolveVelocityStatus(utilization)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "SAFE     | 12.5 | Safe: Only 12.5% of limit used.",
            "MODERATE | 60.0 | Moderate: 60.0% of limit used. You're doing okay.",
            "WARNING  | 83.4 | Warning: 83.4% of limit used. Spend carefully.",
            "CRITICAL | 97.0 | Critical: 97.0% of limit used. Transactions may be declined."
    })
    void velocityMessageMatchesTheStatus(VelocityStatus status, double utilization, String expected) {
        assertThat(helperService.velocityMessage(status, utilization)).isEqualTo(expected);
    }

    // ---------- Billing cycle ----------

    @Test
    void billingCycleIsTheCurrentYearAndMonth() {
        assertThat(helperService.getCurrentBillingCycle()).isEqualTo("2026-07");
    }
}

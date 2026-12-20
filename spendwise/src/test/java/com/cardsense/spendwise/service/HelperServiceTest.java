package com.cardsense.spendwise.service;

import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.VelocityStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class HelperServiceTest {

    private final HelperService helper = new HelperService();

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "Zomato, FOOD", "SWIGGY, FOOD",
            "IRCTC, TRAVEL", "MakeMyTrip, TRAVEL",
            "Amazon, SHOPPING", "Myntra, SHOPPING",
            "Indian Oil, FUEL", "BPCL Petrol Pump, FUEL",
            "Apollo Pharmacy, HEALTHCARE",
            "Netflix, ENTERTAINMENT", "PVR Cinemas, ENTERTAINMENT",
            "Airtel Postpaid, UTILITIES",
            "Udemy, EDUCATION", "Coursera, EDUCATION",
            "Croma Electronics, OTHER",
            "Swiggy Instamart, FOOD", "Ola Cabs, TRAVEL", "HPCL Fuel Station, FUEL",
            "PVR Cinemas, ENTERTAINMENT", "Vi Postpaid, UTILITIES"
    })
    void merchantIsTaggedToCategory(String merchant, SpendCategory expected) {
        assertThat(helper.autoTag(merchant)).isEqualTo(expected);
    }

    // Keywords used to match inside other words, e.g. "ola" in "Motorola"
    @ParameterizedTest(name = "{0} is not mis-tagged")
    @CsvSource({"Motorola Store", "Coca-Cola", "Movie Rental", "HP Laptop Store",
                "Gaslight Bookshop", "Holiday Inn", "Pharmeasy Wellness Box"})
    void keywordsInsideOtherWordsDoNotMatch(String merchant) {
        assertThat(helper.autoTag(merchant)).isEqualTo(SpendCategory.OTHER);
    }

    @Test
    void blankMerchantIsOther() {
        assertThat(helper.autoTag("")).isEqualTo(SpendCategory.OTHER);
        assertThat(helper.autoTag(null)).isEqualTo(SpendCategory.OTHER);
    }

    @Test
    void rewardPointsAreTwoPerHundred() {
        assertThat(helper.calculateRewardPoints(650.0, 2)).isEqualTo(12);
        assertThat(helper.calculateRewardPoints(8500.0, 2)).isEqualTo(170);
        assertThat(helper.calculateRewardPoints(99.0, 2)).isZero();
    }

    @ParameterizedTest(name = "{0}% -> {1}")
    @CsvSource({"0, SAFE", "49.99, SAFE", "50, MODERATE", "79.9, MODERATE",
                "80, WARNING", "94.9, WARNING", "95, CRITICAL", "100, CRITICAL"})
    void velocityStatusFollowsUtilisation(double utilisation, VelocityStatus expected) {
        assertThat(helper.resolveVelocityStatus(utilisation)).isEqualTo(expected);
    }

    @Test
    void billingCycleIsYearDashMonth() {
        assertThat(helper.getCurrentBillingCycle()).matches("\\d{4}-\\d{2}");
    }
}

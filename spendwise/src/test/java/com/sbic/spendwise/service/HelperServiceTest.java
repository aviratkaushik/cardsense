package com.sbic.spendwise.service;

import com.sbic.spendwise.enums.SpendCategory;
import com.sbic.spendwise.enums.VelocityStatus;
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
            "Croma Electronics, OTHER"
    })
    void merchantIsTaggedToCategory(String merchant, SpendCategory expected) {
        assertThat(helper.autoTag(merchant)).isEqualTo(expected);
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

package com.cardsense.spendwise.service;

import com.cardsense.spendwise.dto.response.SpendAnalyticsResponse;
import com.cardsense.spendwise.entity.SpendSummary;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.VelocityStatus;
import com.cardsense.spendwise.exception.ResourceNotFoundException;
import com.cardsense.spendwise.repository.SpendSummaryRepository;
import com.cardsense.spendwise.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SpendSummaryServiceTest {

    private static final String CARD = "4111111111111111";
    private static final String JULY = "2026-07";

    @Mock
    private SpendSummaryRepository summaryRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Captor
    private ArgumentCaptor<SpendSummary> savedSummary;

    // ---------- Updating the summary after a transaction ----------

    @Test
    void firstTransactionOfTheMonthStartsANewSummary() {
        spendingIs(33333.0, row(SpendCategory.FOOD, 33333.0));

        serviceOn("2026-07-10").updateSummary(CARD, JULY, 100000.0, 66667.0);

        SpendSummary summary = savedSummary();
        assertThat(summary.getCardNumber()).isEqualTo(CARD);
        assertThat(summary.getBillingCycle()).isEqualTo(JULY);
        assertThat(summary.getTotalSpend()).isEqualTo(33333.0);
        assertThat(summary.getCreditLimit()).isEqualTo(100000.0);
        assertThat(summary.getAvailableLimit()).isEqualTo(66667.0);
        assertThat(summary.getUtilizationPercentage()).isEqualTo(33.33);
        assertThat(summary.getVelocityStatus()).isEqualTo(VelocityStatus.SAFE);
        assertThat(summary.getTotalTransactions()).isEqualTo(1);
    }

    @Test
    void laterTransactionsUpdateTheSameSummary() {
        SpendSummary existing = SpendSummary.builder().cardNumber(CARD).billingCycle(JULY).totalTransactions(4).build();
        when(summaryRepository.findByCardAndCycleForUpdate(CARD, JULY)).thenReturn(Optional.of(existing));
        spendingIs(85000.0, row(SpendCategory.TRAVEL, 85000.0));

        serviceOn("2026-07-10").updateSummary(CARD, JULY, 100000.0, 15000.0);

        assertThat(savedSummary()).isSameAs(existing);
        assertThat(existing.getTotalTransactions()).isEqualTo(5);
        assertThat(existing.getVelocityStatus()).isEqualTo(VelocityStatus.WARNING);
    }

    @Test
    void categoryWithTheHighestSpendIsTheTopCategory() {
        spendingIs(14350.0,
                row(SpendCategory.FOOD, 650.0),
                row(SpendCategory.TRAVEL, 8500.0),
                row(SpendCategory.SHOPPING, 5200.0));

        serviceOn("2026-07-10").updateSummary(CARD, JULY, 100000.0, 85650.0);

        SpendSummary summary = savedSummary();
        assertThat(summary.getTopCategory()).isEqualTo(SpendCategory.TRAVEL);
        assertThat(summary.getTopCategorySpend()).isEqualTo(8500.0);
    }

    @Test
    void noRecordedSpendCountsAsZero() {
        when(transactionRepository.getTotalSpend(CARD, JULY)).thenReturn(null);

        serviceOn("2026-07-10").updateSummary(CARD, JULY, 100000.0, 100000.0);

        SpendSummary summary = savedSummary();
        assertThat(summary.getTotalSpend()).isZero();
        assertThat(summary.getUtilizationPercentage()).isZero();
        assertThat(summary.getTopCategory()).isEqualTo(SpendCategory.OTHER);
    }

    // ---------- Reading the analytics ----------

    @Test
    void analyticsShowTheSummaryAndTheSpendPerCategory() {
        summaryExists(JULY, 9150.0, 100000.0);
        when(transactionRepository.getSpendByCategory(CARD, JULY)).thenReturn(List.of(
                row(SpendCategory.FOOD, 650.0), row(SpendCategory.TRAVEL, 8500.0)));

        SpendAnalyticsResponse analytics = serviceOn("2026-07-10").getAnalytics(CARD, JULY);

        assertThat(analytics.getTotalSpend()).isEqualTo(9150.0);
        assertThat(analytics.getSpendByCategory()).isEqualTo(Map.of(
                SpendCategory.FOOD, 650.0, SpendCategory.TRAVEL, 8500.0));
        assertThat(analytics.getVelocityMessage()).startsWith("Safe");
    }

    @ParameterizedTest(name = "Rs 10000 spent by {0} -> Rs {2} by month end")
    @CsvSource({
            "2026-07-01, 2026-07, 310000",
            "2026-07-10, 2026-07, 31000",
            "2026-07-31, 2026-07, 10000",
            "2026-02-14, 2026-02, 20000",
            "2028-02-29, 2028-02, 10000"
    })
    void forecastAssumesTheSameDailySpendUntilMonthEnd(String today, String cycle, double expected) {
        summaryExists(cycle, 10000.0, 1000000.0);

        SpendAnalyticsResponse analytics = serviceOn(today).getAnalytics(CARD, cycle);

        assertThat(analytics.getPredictedMonthEndSpend()).isEqualTo(expected);
    }

    @Test
    void finishedMonthIsNotForecast() {
        summaryExists(JULY, 10000.0, 100000.0);

        SpendAnalyticsResponse analytics = serviceOn("2026-08-02").getAnalytics(CARD, JULY);

        assertThat(analytics.getPredictedMonthEndSpend()).isEqualTo(10000.0);
        assertThat(analytics.getPredictionMessage()).isEqualTo("Final spend for 2026-07: ₹10000.0 (10.0% of limit)");
    }

    @ParameterizedTest(name = "forecast 31000 with limit {0} -> warning {1}")
    @CsvSource({"30999, true", "31000, false"})
    void forecastAboveTheLimitGivesAWarning(double limit, boolean warned) {
        summaryExists(JULY, 10000.0, limit);

        String message = serviceOn("2026-07-10").getAnalytics(CARD, JULY).getPredictionMessage();

        assertThat(message.contains("exceed")).isEqualTo(warned);
        assertThat(message).contains("31000.0");
    }

    @Test
    void monthWithoutDataGivesNotFoundError() {
        assertThatThrownBy(() -> serviceOn("2026-07-10").getAnalytics(CARD, "2020-01"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("2020-01");
    }

    // ---------- Helpers ----------

    private SpendSummaryService serviceOn(String date) {
        Clock clock = Clock.fixed(Instant.parse(date + "T10:00:00Z"), ZoneOffset.UTC);
        return new SpendSummaryService(summaryRepository, transactionRepository, new HelperService(clock), clock);
    }

    private Object[] row(SpendCategory category, double spend) {
        return new Object[]{category, spend};
    }

    private void spendingIs(double total, Object[]... categories) {
        when(transactionRepository.getTotalSpend(CARD, JULY)).thenReturn(total);
        when(transactionRepository.getSpendByCategory(CARD, JULY)).thenReturn(List.of(categories));
    }

    private SpendSummary summaryExists(String cycle, double totalSpend, double creditLimit) {
        SpendSummary summary = SpendSummary.builder()
                .cardNumber(CARD)
                .billingCycle(cycle)
                .totalSpend(totalSpend)
                .creditLimit(creditLimit)
                .availableLimit(creditLimit - totalSpend)
                .utilizationPercentage(10.0)
                .velocityStatus(VelocityStatus.SAFE)
                .totalTransactions(1)
                .build();
        when(summaryRepository.findByCardNumberAndBillingCycle(CARD, cycle)).thenReturn(Optional.of(summary));
        return summary;
    }

    private SpendSummary savedSummary() {
        verify(summaryRepository).save(savedSummary.capture());
        return savedSummary.getValue();
    }
}

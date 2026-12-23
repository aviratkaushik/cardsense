package com.cardsense.spendwise.service;

import com.cardsense.spendwise.dto.response.SpendAnalyticsResponse;
import com.cardsense.spendwise.entity.SpendSummary;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.VelocityStatus;
import com.cardsense.spendwise.repository.SpendSummaryRepository;
import com.cardsense.spendwise.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SpendSummaryService {

    private final SpendSummaryRepository summaryRepository;
    private final TransactionRepository transactionRepository;
    private final HelperService helperService;
    private final Clock clock;

    // Called after every successful transaction
    public void updateSummary(String cardNumber,
                              String billingCycle,
                              Double creditLimit,
                              Double newAvailableLimit) {

        SpendSummary summary = summaryRepository
                .findByCardNumberAndBillingCycle(cardNumber, billingCycle)
                .orElse(SpendSummary.builder()
                        .cardNumber(cardNumber)
                        .billingCycle(billingCycle)
                        .totalTransactions(0)
                        .build());

        Double totalSpend = transactionRepository.getTotalSpend(cardNumber, billingCycle);
        totalSpend = totalSpend != null ? totalSpend : 0.0;

        double utilization = (totalSpend / creditLimit) * 100;
        utilization = Math.round(utilization * 100.0) / 100.0;

        VelocityStatus velocity = helperService.resolveVelocityStatus(utilization);

        // Find top spending category
        List<Object[]> categorySpend = transactionRepository.getSpendByCategory(cardNumber, billingCycle);

        SpendCategory topCategory = SpendCategory.OTHER;
        Double topSpend = 0.0;
        Map<SpendCategory, Double> categoryMap = new HashMap<>();

        for (Object[] row : categorySpend) {
            SpendCategory cat = (SpendCategory) row[0];
            Double spend = (Double) row[1];
            categoryMap.put(cat, spend);
            if (spend > topSpend) {
                topSpend = spend;
                topCategory = cat;
            }
        }

        summary.setTotalSpend(totalSpend);
        summary.setCreditLimit(creditLimit);
        summary.setAvailableLimit(newAvailableLimit);
        summary.setUtilizationPercentage(utilization);
        summary.setVelocityStatus(velocity);
        summary.setTopCategory(topCategory);
        summary.setTopCategorySpend(topSpend);
        summary.setTotalTransactions(summary.getTotalTransactions() + 1);

        summaryRepository.save(summary);
    }

    public SpendAnalyticsResponse getAnalytics(String cardNumber, String billingCycle) {

        SpendSummary summary = summaryRepository.findByCardNumberAndBillingCycle(cardNumber, billingCycle)
                .orElseThrow(() ->
                        new com.cardsense.spendwise.exception
                                .ResourceNotFoundException("No data for card " + cardNumber + " in cycle " + billingCycle));

        // Category spend map
        List<Object[]> rawCategory = transactionRepository.getSpendByCategory(cardNumber, billingCycle);
        Map<SpendCategory, Double> categoryMap = new HashMap<>();
        for (Object[] row : rawCategory) {
            categoryMap.put((SpendCategory) row[0], (Double) row[1]);
        }

        // Bill prediction
        double predicted = predictMonthEndSpend(summary.getTotalSpend(), billingCycle);
        String predictionMsg = buildPredictionMessage(predicted, summary.getCreditLimit());

        return SpendAnalyticsResponse.builder()
                .cardNumber(cardNumber)
                .billingCycle(billingCycle)
                .totalSpend(summary.getTotalSpend())
                .creditLimit(summary.getCreditLimit())
                .availableLimit(summary.getAvailableLimit())
                .utilizationPercentage(summary.getUtilizationPercentage())
                .velocityStatus(summary.getVelocityStatus())
                .velocityMessage(helperService.velocityMessage(summary.getVelocityStatus(), summary.getUtilizationPercentage()))
                .spendByCategory(categoryMap)
                .topCategory(summary.getTopCategory())
                .topCategorySpend(summary.getTopCategorySpend())
                .totalTransactions(summary.getTotalTransactions())
                .predictedMonthEndSpend(predicted)
                .predictionMessage(predictionMsg)
                .build();
    }

    // Simple linear prediction based on days elapsed
    private double predictMonthEndSpend(Double currentSpend, String billingCycle) {
        int today = java.time.LocalDate.now(clock).getDayOfMonth();
        int daysInMonth = java.time.YearMonth.now(clock).lengthOfMonth();
        if (today == 0) return currentSpend;
        double dailyRate = currentSpend / today;
        return Math.round(dailyRate * daysInMonth * 100.0) / 100.0;
    }

    private String buildPredictionMessage(double predicted, double limit) {
        if (predicted > limit) {
            return "At this rate, you will exceed your " + "credit limit this month. " + "Predicted spend: ₹" + predicted;
        }
        double pct = Math.round((predicted / limit) * 100 * 100.0) / 100.0;
        return "Predicted month-end spend: ₹" + predicted + " (" + pct + "% of limit)";
    }
}
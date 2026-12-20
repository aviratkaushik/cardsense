package com.cardsense.spendwise.dto.response;

import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.VelocityStatus;
import lombok.*;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpendAnalyticsResponse {
    private String cardNumber;
    private String billingCycle;
    private Double totalSpend;
    private Double creditLimit;
    private Double availableLimit;
    private Double utilizationPercentage;
    private VelocityStatus velocityStatus;
    private String velocityMessage;
    private Map<SpendCategory, Double> spendByCategory;
    private SpendCategory topCategory;
    private Double topCategorySpend;
    private Integer totalTransactions;

    // Bill prediction
    private Double predictedMonthEndSpend;
    private String predictionMessage;
}

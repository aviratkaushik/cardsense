package com.cardsense.spendwise.dto.response;

import lombok.*;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RewardResponse {
    private String cardNumber;
    private Integer totalPoints;
    private Integer redeemedPoints;
    private Integer availablePoints;
    private LocalDate pointsExpiryDate;
    private Integer daysUntilExpiry;
    private String expiryWarning;
    private Double pointsValueInRupees;
}

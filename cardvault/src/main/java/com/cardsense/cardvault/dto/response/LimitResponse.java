package com.cardsense.cardvault.dto.response;

import lombok.*;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LimitResponse {
    private String cardNumber;
    private Double totalLimit;
    private Double usedLimit;
    private Double availableLimit;
    private Double utilizationPercentage;
}

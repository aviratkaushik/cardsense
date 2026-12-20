package com.cardsense.spendwise.dto.response;

import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import lombok.*;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransactionResponse {
    private Long id;
    private String cardNumber;
    private String merchantName;
    private Double amount;
    private SpendCategory category;
    private TransactionStatus status;
    private String declineReason;
    private Integer rewardPointsEarned;
    private String billingCycle;
    private LocalDateTime transactionTime;
}

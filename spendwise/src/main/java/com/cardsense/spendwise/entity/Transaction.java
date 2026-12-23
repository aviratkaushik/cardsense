package com.cardsense.spendwise.entity;

import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "transactions", indexes = @Index(columnList = "cardNumber, billingCycle"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String cardNumber;

    @NotBlank
    private String merchantName;

    @NotNull
    @Min(1)
    private Double amount;

    @Enumerated(EnumType.STRING)
    private SpendCategory category;

    @Enumerated(EnumType.STRING)
    private TransactionStatus status;

    private String declineReason;

    private LocalDateTime transactionTime;

    // billing cycle — format: 2024-07
    private String billingCycle;

    private Integer rewardPointsEarned;
}

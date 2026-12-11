package com.sbic.spendwise.entity;

import com.sbic.spendwise.enums.SpendCategory;
import com.sbic.spendwise.enums.VelocityStatus;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "spend_summaries")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpendSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String cardNumber;

    private String billingCycle;

    private Double totalSpend;

    private Double creditLimit;

    private Double availableLimit;

    private Double utilizationPercentage;

    @Enumerated(EnumType.STRING)
    private VelocityStatus velocityStatus;

    @Enumerated(EnumType.STRING)
    private SpendCategory topCategory;

    private Double topCategorySpend;

    private Integer totalTransactions;
}


package com.cardsense.spendwise.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity
@Table(name = "reward_accounts")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RewardAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String cardNumber;

    private Integer totalPoints;

    private Integer redeemedPoints;

    private Integer availablePoints;

    private LocalDate lastEarnedDate;

    private LocalDate pointsExpiryDate;
}
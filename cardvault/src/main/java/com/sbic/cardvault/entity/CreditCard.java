package com.sbic.cardvault.entity;

import com.sbic.cardvault.enums.CardStatus;
import com.sbic.cardvault.enums.CardType;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name="credit_cards")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique=true)
    private String cardNumber;

    @ManyToOne
    @JoinColumn(name="customer_id")
    private Customer customer;

    @Enumerated(EnumType.STRING)
    private CardType cardType;

    @Enumerated(EnumType.STRING)
    private CardStatus cardStatus;

    private Double creditLimit;
    private Double usedLimit;
    private Double availableLimit;

    private Integer rewardPoints = 0;

    private LocalDate issueDate;
    private LocalDate expiryDate;

    private LocalDateTime lastUpdated;
}

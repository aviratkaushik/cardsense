package com.cardsense.cardvault.dto.response;

import com.cardsense.cardvault.enums.CardType;
import com.cardsense.cardvault.enums.CardStatus;
import lombok.*;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class CardResponse {
    private Long id;
    private String cardNumber;
    private String customerName;
    private CardType cardType;
    private CardStatus cardStatus;
    private Double creditLimit;
    private Double usedLimit;
    private Double availableLimit;
    private Integer rewardPoints;
    private LocalDate issueDate;
    private LocalDate expiryDate;
}

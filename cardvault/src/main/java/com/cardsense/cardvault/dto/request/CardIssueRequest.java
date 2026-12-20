package com.cardsense.cardvault.dto.request;

import com.cardsense.cardvault.enums.CardType;
import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CardIssueRequest {
    @NotNull(message = "Customer ID is required")
    private Long customerId;

    @NotNull(message = "Card type is required")
    private CardType cardType;
}

package com.cardsense.spendwise.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BillPaymentRequest {

    @NotBlank
    private String cardNumber;

    @NotBlank
    private String billingCycle;

    @NotNull
    @Min(value = 1, message = "Payment must be at least ₹1")
    private Double amountPaid;
}

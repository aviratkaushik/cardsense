package com.cardsense.spendwise.dto.response;

import com.cardsense.spendwise.enums.BillStatus;
import lombok.*;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BillResponse {
    private Long id;
    private String cardNumber;
    private String billingCycle;
    private Double totalSpend;
    private Double minimumDue;
    private Double totalDue;
    private LocalDate dueDate;
    private BillStatus billStatus;
    private Double amountPaid;
    private Double remainingDue;
    private LocalDate generatedDate;
    private String paymentMessage;
}

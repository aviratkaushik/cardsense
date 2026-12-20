package com.cardsense.cardvault.dto.response;

import com.cardsense.cardvault.enums.CreditScoreBand;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerResponse {
    private Long id;
    private String fullName;
    private String panNumber;
    private Double monthlyIncome;
    private Integer creditScore;
    private CreditScoreBand creditScoreBand;
    private String phone;
    private String email;
    private Boolean kycVerified;
}

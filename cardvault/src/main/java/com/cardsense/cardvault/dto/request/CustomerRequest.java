package com.cardsense.cardvault.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRequest {

    @NotBlank(message = "Full name is required")
    private String fullName;

    @NotBlank(message = "PAN number is required")
    @Pattern(regexp = "[A-Z]{5}[0-9]{4}[A-Z]", message = "Invalid PAN format")
    private String panNumber;

    @NotBlank(message = "Aadhaar number is required")
    @Size(min = 12, max = 12)
    private String aadhaarNumber;

    @NotNull(message = "Monthly income is required")
    @Min(value=10000, message = "Minimum income is Rs.10000")
    private Double monthlyIncome;

    @NotNull(message = "Credit Score is required")
    @Min(value=300, message = "Minimum credit score is 300")
    @Max(value=900, message = "Maximum credit score is 900")
    private Integer creditScore;

    @NotBlank(message = "Phone number is required")
    @Size(min=10,max=10, message = "Phone number must be 10 digits")
    private String phone;

    @Email(message = "Invalid email")
    private String email;
}

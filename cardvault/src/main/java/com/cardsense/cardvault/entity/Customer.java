package com.cardsense.cardvault.entity;

import com.cardsense.cardvault.enums.CreditScoreBand;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

@Entity
@Table(name="customers")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String fullName;

    @NotBlank
    @Column(unique=true)
    private String panNumber;

    @NotBlank
    @Column(unique=true)
    private String aadhaarNumber;

    @NotNull
    @Min(10000)
    private Double monthlyIncome;

    @NotNull
    @Min(300) @Max(900)
    private Integer creditScore;

    @Enumerated(EnumType.STRING)
    private CreditScoreBand creditScoreBand;

    @NotBlank
    @Size(min=10,max=10)
    private String phone;

    @Email
    private String email;

    private Boolean kycVerified = false;
}
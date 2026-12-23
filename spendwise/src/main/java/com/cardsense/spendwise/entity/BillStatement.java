package com.cardsense.spendwise.entity;

import com.cardsense.spendwise.enums.BillStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity
@Table(name = "bill_statements", uniqueConstraints = @UniqueConstraint(columnNames = {"cardNumber", "billingCycle"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BillStatement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String cardNumber;

    private String billingCycle;

    private Double totalSpend;

    private Double minimumDue;

    private Double totalDue;

    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    private BillStatus billStatus;

    private Double amountPaid;

    private LocalDate generatedDate;
}
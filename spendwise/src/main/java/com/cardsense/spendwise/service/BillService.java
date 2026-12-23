package com.cardsense.spendwise.service;

import com.cardsense.spendwise.client.CardVaultClient;
import com.cardsense.spendwise.dto.request.BillPaymentRequest;
import com.cardsense.spendwise.dto.response.BillResponse;
import com.cardsense.spendwise.entity.BillStatement;
import com.cardsense.spendwise.enums.BillStatus;
import com.cardsense.spendwise.exception.ResourceNotFoundException;
import com.cardsense.spendwise.exception.TransactionException;
import com.cardsense.spendwise.repository.BillStatementRepository;
import com.cardsense.spendwise.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BillService {

    private final BillStatementRepository billRepository;
    private final TransactionRepository transactionRepository;
    private final HelperService helperService;
    private final CardVaultClient cardVaultClient;
    private final Clock clock;

    @Value("${spend.bill.minimum.due.percentage}")
    private double minimumDuePercentage;

    public BillResponse generateBill(String cardNumber, String billingCycle) {

        // Check if bill already exists
        if (billRepository.findByCardNumberAndBillingCycle(cardNumber, billingCycle).isPresent()) {
            throw new TransactionException("Bill already generated for cycle: " + billingCycle);
        }

        Double totalSpend = transactionRepository.getTotalSpend(cardNumber, billingCycle);

        if (totalSpend == null || totalSpend == 0) {throw new TransactionException("No transactions found for cycle: " + billingCycle);
        }

        double minimumDue = roundToPaise(totalSpend * (minimumDuePercentage / 100));

        BillStatement bill = BillStatement.builder()
                .cardNumber(cardNumber)
                .billingCycle(billingCycle)
                .totalSpend(totalSpend)
                .minimumDue(minimumDue)
                .totalDue(totalSpend)
                .dueDate(LocalDate.now(clock).plusDays(20))
                .billStatus(BillStatus.GENERATED)
                .amountPaid(0.0)
                .generatedDate(LocalDate.now(clock))
                .build();

        return mapToResponse(billRepository.save(bill));
    }

    // The bill stays locked until the payment is stored, so clicking "pay" twice can't pay twice
    @Transactional
    public BillResponse payBill(BillPaymentRequest req) {
        BillStatement bill = billRepository.findByCardAndCycleForUpdate(req.getCardNumber(), req.getBillingCycle())
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found"));

        if (bill.getBillStatus() == BillStatus.PAID) {
            throw new TransactionException("Bill is already fully paid");
        }

        double remainingDue = roundToPaise(bill.getTotalDue() - bill.getAmountPaid());

        // Reject payments larger than what is still owed
        if (req.getAmountPaid() > remainingDue) {
            throw new TransactionException("Payment of ₹" + req.getAmountPaid()
                    + " exceeds remaining due of ₹" + remainingDue);
        }

        // Restore the credit limit in CardVault first; if that fails the payment is not recorded
        cardVaultClient.restoreLimit(req.getCardNumber(), req.getAmountPaid());

        double newPaid = roundToPaise(bill.getAmountPaid() + req.getAmountPaid());
        bill.setAmountPaid(newPaid);

        if (newPaid >= bill.getTotalDue()) {
            bill.setBillStatus(BillStatus.PAID);
        } else {
            bill.setBillStatus(BillStatus.PARTIALLY_PAID);
        }

        return mapToResponse(billRepository.save(bill));
    }

    public BillResponse getBill(String cardNumber, String billingCycle) {
        return mapToResponse(
                billRepository.findByCardNumberAndBillingCycle(cardNumber, billingCycle)
                        .orElseThrow(() -> new ResourceNotFoundException("Bill not found for cycle: " + billingCycle)));
    }

    public List<BillResponse> getAllBills(String cardNumber) {
        return billRepository.findByCardNumber(cardNumber)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // Adding decimals leaves tiny errors (1000.0999999999999), which would stop a bill from ever being fully paid
    private double roundToPaise(double amount) {
        return Math.round(amount * 100.0) / 100.0;
    }

    private BillResponse mapToResponse(BillStatement b) {
        double remaining = roundToPaise(b.getTotalDue() - b.getAmountPaid());
        remaining = Math.max(0, remaining);

        String msg = switch (b.getBillStatus()) {
            case PAID -> "Bill fully paid. Thank you!";
            case PARTIALLY_PAID -> "Partial payment received. " + "Remaining due: ₹" + remaining;
            case OVERDUE -> "Bill overdue! Please pay immediately " + "to avoid charges.";
            case GENERATED -> "Bill generated. Due date: " + b.getDueDate();
        };

        return BillResponse.builder()
                .id(b.getId())
                .cardNumber(b.getCardNumber())
                .billingCycle(b.getBillingCycle())
                .totalSpend(b.getTotalSpend())
                .minimumDue(b.getMinimumDue())
                .totalDue(b.getTotalDue())
                .dueDate(b.getDueDate())
                .billStatus(b.getBillStatus())
                .amountPaid(b.getAmountPaid())
                .remainingDue(remaining)
                .generatedDate(b.getGeneratedDate())
                .paymentMessage(msg)
                .build();
    }
}
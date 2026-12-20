package com.cardsense.spendwise.service;

import com.cardsense.spendwise.client.CardVaultClient;
import com.cardsense.spendwise.dto.request.BillPaymentRequest;
import com.cardsense.spendwise.dto.response.BillResponse;
import com.cardsense.spendwise.entity.BillStatement;
import com.cardsense.spendwise.enums.BillStatus;
import com.cardsense.spendwise.exception.TransactionException;
import com.cardsense.spendwise.repository.BillStatementRepository;
import com.cardsense.spendwise.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillServiceTest {

    private static final String CARD = "4111111111111111";
    private static final String CYCLE = "2026-07";

    @Mock private BillStatementRepository billRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private HelperService helperService;
    @Mock private CardVaultClient cardVaultClient;
    @InjectMocks private BillService billService;

    private BillStatement bill(double totalDue, double paid, BillStatus status) {
        BillStatement b = BillStatement.builder()
                .id(1L).cardNumber(CARD).billingCycle(CYCLE)
                .totalSpend(totalDue).totalDue(totalDue).minimumDue(totalDue * 0.05)
                .amountPaid(paid).billStatus(status)
                .dueDate(LocalDate.now().plusDays(20)).generatedDate(LocalDate.now())
                .build();
        when(billRepository.findByCardNumberAndBillingCycle(CARD, CYCLE)).thenReturn(Optional.of(b));
        return b;
    }

    private void saveReturnsArgument() {
        when(billRepository.save(any(BillStatement.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void generateBillSetsFivePercentMinimumDue() {
        ReflectionTestUtils.setField(billService, "minimumDuePercentage", 5.0);
        when(billRepository.findByCardNumberAndBillingCycle(CARD, CYCLE)).thenReturn(Optional.empty());
        when(transactionRepository.getTotalSpend(CARD, CYCLE)).thenReturn(14350.0);
        saveReturnsArgument();

        BillResponse r = billService.generateBill(CARD, CYCLE);

        assertThat(r.getTotalDue()).isEqualTo(14350.0);
        assertThat(r.getMinimumDue()).isEqualTo(717.5);
        assertThat(r.getDueDate()).isEqualTo(LocalDate.now().plusDays(20));
        assertThat(r.getBillStatus()).isEqualTo(BillStatus.GENERATED);
    }

    @Test
    void generatingTheSameBillTwiceFails() {
        bill(14350, 0, BillStatus.GENERATED);
        assertThatThrownBy(() -> billService.generateBill(CARD, CYCLE))
                .isInstanceOf(TransactionException.class);
    }

    @Test
    void partialPaymentRestoresThatAmount() {
        bill(9350, 0, BillStatus.GENERATED);
        saveReturnsArgument();

        BillResponse r = billService.payBill(new BillPaymentRequest(CARD, CYCLE, 5000.0));

        assertThat(r.getBillStatus()).isEqualTo(BillStatus.PARTIALLY_PAID);
        assertThat(r.getRemainingDue()).isEqualTo(4350.0);
        verify(cardVaultClient).restoreLimit(CARD, 5000.0);
    }

    @Test
    void payingExactRemainderMarksBillPaid() {
        bill(9350, 5000, BillStatus.PARTIALLY_PAID);
        saveReturnsArgument();

        BillResponse r = billService.payBill(new BillPaymentRequest(CARD, CYCLE, 4350.0));

        assertThat(r.getBillStatus()).isEqualTo(BillStatus.PAID);
        assertThat(r.getRemainingDue()).isZero();
        verify(cardVaultClient).restoreLimit(CARD, 4350.0);
    }

    @Test
    void overpaymentIsRejectedAndNothingChanges() {
        BillStatement b = bill(9350, 0, BillStatus.GENERATED);

        assertThatThrownBy(() -> billService.payBill(new BillPaymentRequest(CARD, CYCLE, 9400.0)))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("exceeds remaining due");

        assertThat(b.getAmountPaid()).isZero();
        verify(cardVaultClient, never()).restoreLimit(anyString(), anyDouble());
        verify(billRepository, never()).save(any());
    }

    @Test
    void payingAPaidBillFails() {
        bill(9350, 9350, BillStatus.PAID);
        assertThatThrownBy(() -> billService.payBill(new BillPaymentRequest(CARD, CYCLE, 100.0)))
                .isInstanceOf(TransactionException.class);
    }

    @Test
    void paymentIsNotRecordedWhenCardVaultIsDown() {
        BillStatement b = bill(9350, 0, BillStatus.GENERATED);
        doThrow(new TransactionException("down")).when(cardVaultClient).restoreLimit(CARD, 5000.0);

        assertThatThrownBy(() -> billService.payBill(new BillPaymentRequest(CARD, CYCLE, 5000.0)))
                .isInstanceOf(TransactionException.class);

        assertThat(b.getAmountPaid()).isZero();
        verify(billRepository, never()).save(any());
    }
}

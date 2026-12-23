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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillServiceTest {

    private static final String CARD = "4111111111111111";
    private static final String CYCLE = "2026-07";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-07-31T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private BillStatementRepository billRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CardVaultClient cardVaultClient;

    private BillService billService;

    @BeforeEach
    void createService() {
        billService = new BillService(billRepository, transactionRepository,
                new HelperService(CLOCK), cardVaultClient, CLOCK);
        ReflectionTestUtils.setField(billService, "minimumDuePercentage", 5.0);
    }

    // ---------- Generating a bill ----------

    @Test
    void billContainsTheMonthsSpendAndIsDueIn20Days() {
        when(transactionRepository.getTotalSpend(CARD, CYCLE)).thenReturn(14350.0);
        databaseSavesBills();

        BillResponse bill = billService.generateBill(CARD, CYCLE);

        assertThat(bill.getTotalSpend()).isEqualTo(14350.0);
        assertThat(bill.getTotalDue()).isEqualTo(14350.0);
        assertThat(bill.getRemainingDue()).isEqualTo(14350.0);
        assertThat(bill.getAmountPaid()).isZero();
        assertThat(bill.getBillStatus()).isEqualTo(BillStatus.GENERATED);
        assertThat(bill.getGeneratedDate()).isEqualTo(LocalDate.of(2026, 7, 31));
        assertThat(bill.getDueDate()).isEqualTo(LocalDate.of(2026, 8, 20));
        assertThat(bill.getPaymentMessage()).contains("2026-08-20");
    }

    @ParameterizedTest(name = "spend {0} -> minimum due {1}")
    @CsvSource({"10000, 500", "14350, 717.5", "333.33, 16.67"})
    void minimumDueIsFivePercentRoundedToPaise(double spend, double expected) {
        when(transactionRepository.getTotalSpend(CARD, CYCLE)).thenReturn(spend);
        databaseSavesBills();

        assertThat(billService.generateBill(CARD, CYCLE).getMinimumDue()).isEqualTo(expected);
    }

    @Test
    void sameMonthCannotBeBilledTwice() {
        billExists(9350, 0, BillStatus.GENERATED);

        assertThatThrownBy(() -> billService.generateBill(CARD, CYCLE))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("already generated");

        verify(billRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = 0.0)
    void monthWithoutSpendingHasNoBill(Double spend) {
        when(transactionRepository.getTotalSpend(CARD, CYCLE)).thenReturn(spend);

        assertThatThrownBy(() -> billService.generateBill(CARD, CYCLE))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("No transactions");

        verify(billRepository, never()).save(any());
    }

    // ---------- Paying a bill ----------

    @Test
    void partialPaymentLeavesTheRestDue() {
        billExistsForPayment(9350, 0, BillStatus.GENERATED);
        databaseSavesBills();

        BillResponse bill = pay(5000);

        assertThat(bill.getBillStatus()).isEqualTo(BillStatus.PARTIALLY_PAID);
        assertThat(bill.getAmountPaid()).isEqualTo(5000.0);
        assertThat(bill.getRemainingDue()).isEqualTo(4350.0);
        assertThat(bill.getPaymentMessage()).contains("4350.0");
    }

    @Test
    void payingTheExactRemainderCompletesTheBill() {
        billExistsForPayment(9350, 5000, BillStatus.PARTIALLY_PAID);
        databaseSavesBills();

        BillResponse bill = pay(4350);

        assertThat(bill.getBillStatus()).isEqualTo(BillStatus.PAID);
        assertThat(bill.getRemainingDue()).isZero();
        assertThat(bill.getPaymentMessage()).contains("fully paid");
    }

    @Test
    void billIsPaidOffEvenWhenPartPaymentsDoNotAddUpExactly() {
        // In Java, 1.0 + 33.3 + 965.8 is 1000.0999999999999, not 1000.1
        billExistsForPayment(1000.10, 0, BillStatus.GENERATED);
        databaseSavesBills();

        pay(1);
        pay(33.30);
        BillResponse bill = pay(965.80);

        assertThat(bill.getBillStatus()).isEqualTo(BillStatus.PAID);
        assertThat(bill.getAmountPaid()).isEqualTo(1000.10);
        assertThat(bill.getRemainingDue()).isZero();
    }

    @Test
    void overpaymentIsRejectedAndNothingChanges() {
        BillStatement bill = billExistsForPayment(9350, 0, BillStatus.GENERATED);

        assertThatThrownBy(() -> pay(9350.01))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("exceeds remaining due");

        assertThat(bill.getAmountPaid()).isZero();
        verifyNoInteractions(cardVaultClient);
        verify(billRepository, never()).save(any());
    }

    @Test
    void secondPaymentCannotBeMoreThanWhatIsLeft() {
        billExistsForPayment(9350, 5000, BillStatus.PARTIALLY_PAID);

        assertThatThrownBy(() -> pay(4350.01))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("4350.0");

        verifyNoInteractions(cardVaultClient);
    }

    @Test
    void paidBillCannotBePaidAgain() {
        billExistsForPayment(9350, 9350, BillStatus.PAID);

        assertThatThrownBy(() -> pay(1))
                .isInstanceOf(TransactionException.class)
                .hasMessageContaining("already fully paid");

        verifyNoInteractions(cardVaultClient);
    }

    @Test
    void limitIsGivenBackBeforeThePaymentIsRecorded() {
        BillStatement bill = billExistsForPayment(9350, 0, BillStatus.GENERATED);
        databaseSavesBills();

        pay(5000);

        InOrder order = inOrder(cardVaultClient, billRepository);
        order.verify(cardVaultClient).restoreLimit(CARD, 5000.0);
        order.verify(billRepository).save(bill);
    }

    @Test
    void paymentIsNotRecordedWhenCardVaultIsDown() {
        BillStatement bill = billExistsForPayment(9350, 0, BillStatus.GENERATED);
        doThrow(new TransactionException("CardVault is down")).when(cardVaultClient).restoreLimit(CARD, 5000.0);

        assertThatThrownBy(() -> pay(5000)).isInstanceOf(TransactionException.class);

        assertThat(bill.getAmountPaid()).isZero();
        assertThat(bill.getBillStatus()).isEqualTo(BillStatus.GENERATED);
        verify(billRepository, never()).save(any());
    }

    @Test
    void unknownBillCannotBePaid() {
        assertThatThrownBy(() -> pay(100)).isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(cardVaultClient);
    }

    // ---------- Finding bills ----------

    @Test
    void overdueBillAsksForImmediatePayment() {
        billExists(9350, 0, BillStatus.OVERDUE);

        assertThat(billService.getBill(CARD, CYCLE).getPaymentMessage()).contains("overdue");
    }

    @Test
    void missingBillGivesNotFoundError() {
        assertThatThrownBy(() -> billService.getBill(CARD, "2020-01"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("2020-01");
    }

    @Test
    void allBillsOfACardAreListed() {
        when(billRepository.findByCardNumber(CARD)).thenReturn(List.of(
                bill("2026-06", 1000, 1000, BillStatus.PAID),
                bill("2026-07", 2000, 0, BillStatus.GENERATED)));

        assertThat(billService.getAllBills(CARD)).extracting(BillResponse::getBillingCycle)
                .containsExactly("2026-06", "2026-07");
    }

    // ---------- Helpers ----------

    private BillResponse pay(double amount) {
        return billService.payBill(new BillPaymentRequest(CARD, CYCLE, amount));
    }

    private BillStatement bill(String cycle, double due, double paid, BillStatus status) {
        return BillStatement.builder()
                .cardNumber(CARD)
                .billingCycle(cycle)
                .totalSpend(due)
                .totalDue(due)
                .minimumDue(due * 0.05)
                .amountPaid(paid)
                .billStatus(status)
                .dueDate(LocalDate.of(2026, 8, 20))
                .generatedDate(LocalDate.of(2026, 7, 31))
                .build();
    }

    private BillStatement billExists(double due, double paid, BillStatus status) {
        BillStatement bill = bill(CYCLE, due, paid, status);
        when(billRepository.findByCardNumberAndBillingCycle(CARD, CYCLE)).thenReturn(Optional.of(bill));
        return bill;
    }

    // Paying must go through the lookup that locks the bill
    private BillStatement billExistsForPayment(double due, double paid, BillStatus status) {
        BillStatement bill = bill(CYCLE, due, paid, status);
        when(billRepository.findByCardAndCycleForUpdate(CARD, CYCLE)).thenReturn(Optional.of(bill));
        return bill;
    }

    private void databaseSavesBills() {
        when(billRepository.save(any(BillStatement.class))).thenAnswer(call -> call.getArgument(0));
    }
}

package com.cardsense.spendwise.service;

import com.cardsense.spendwise.client.CardVaultClient;
import com.cardsense.spendwise.dto.request.TransactionRequest;
import com.cardsense.spendwise.dto.response.TransactionResponse;
import com.cardsense.spendwise.entity.Transaction;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import com.cardsense.spendwise.exception.TransactionException;
import com.cardsense.spendwise.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    private static final String CARD = "4111111111111111";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-07-31T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CardVaultClient cardVaultClient;

    @Mock
    private SpendSummaryService spendSummaryService;

    @Mock
    private RewardService rewardService;

    @Captor
    private ArgumentCaptor<Transaction> savedTransaction;

    private TransactionService transactionService;

    @BeforeEach
    void createService() {
        transactionService = new TransactionService(transactionRepository, cardVaultClient,
                new HelperService(CLOCK), spendSummaryService, rewardService, CLOCK);
        ReflectionTestUtils.setField(transactionService, "pointsPerHundred", 2);
    }

    // ---------- Approved ----------

    @Test
    void approvedTransactionIsSavedWithEverythingFilledIn() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(650);
        databaseSavesTransactions();

        TransactionResponse response = swipe("Zomato", 650);

        verify(transactionRepository).save(savedTransaction.capture());
        Transaction saved = savedTransaction.getValue();
        assertThat(saved.getCardNumber()).isEqualTo(CARD);
        assertThat(saved.getMerchantName()).isEqualTo("Zomato");
        assertThat(saved.getAmount()).isEqualTo(650.0);
        assertThat(saved.getCategory()).isEqualTo(SpendCategory.FOOD);
        assertThat(saved.getStatus()).isEqualTo(TransactionStatus.SUCCESS);
        assertThat(saved.getDeclineReason()).isNull();
        assertThat(saved.getRewardPointsEarned()).isEqualTo(12);
        assertThat(saved.getBillingCycle()).isEqualTo("2026-07");
        assertThat(saved.getTransactionTime()).isEqualTo(LocalDateTime.of(2026, 7, 31, 10, 0));
        assertThat(response.getStatus()).isEqualTo(TransactionStatus.SUCCESS);
        assertThat(response.getRewardPointsEarned()).isEqualTo(12);
    }

    @Test
    void approvedTransactionUpdatesLimitPointsAndSummary() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(650);
        databaseSavesTransactions();

        swipe("Zomato", 650);

        verify(cardVaultClient).updateUsedLimit(CARD, 650.0);
        verify(cardVaultClient).addRewardPoints(CARD, 12);
        verify(rewardService).addPoints(CARD, 12);
        verify(spendSummaryService).updateSummary(CARD, "2026-07", 100000.0, 79350.0);
    }

    @Test
    void spendingExactlyTheAvailableLimitIsApproved() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(80000);
        databaseSavesTransactions();

        assertThat(swipe("Amazon", 80000).getStatus()).isEqualTo(TransactionStatus.SUCCESS);
    }

    @Test
    void limitIsTakenBeforeTheTransactionIsRecorded() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(650);
        databaseSavesTransactions();

        swipe("Zomato", 650);

        InOrder order = inOrder(cardVaultClient, transactionRepository, rewardService);
        order.verify(cardVaultClient).updateUsedLimit(CARD, 650.0);
        order.verify(transactionRepository).save(any());
        order.verify(rewardService).addPoints(CARD, 12);
    }

    @Test
    void limitIsGivenBackWhenTheTransactionCannotBeSaved() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(650);
        when(transactionRepository.save(any())).thenThrow(new IllegalStateException("database is down"));

        assertThatThrownBy(() -> swipe("Zomato", 650)).isInstanceOf(IllegalStateException.class);

        verify(cardVaultClient).restoreLimit(CARD, 650.0);
        verifyNoInteractions(rewardService, spendSummaryService);
    }

    @Test
    void pointsAreAddedOnASecondTryIfAnotherPurchaseJustOpenedTheAccount() {
        cardHasLimit(100000, 80000);
        cardVaultAcceptsDeduction(650);
        databaseSavesTransactions();
        doThrow(new DataIntegrityViolationException("already exists")).doNothing()
                .when(rewardService).addPoints(CARD, 12);

        assertThat(swipe("Zomato", 650).getStatus()).isEqualTo(TransactionStatus.SUCCESS);

        verify(rewardService, times(2)).addPoints(CARD, 12);
    }

    // ---------- Declined ----------

    @Test
    void refusalByCardVaultIsADecline() {
        cardHasLimit(100000, 80000);
        when(cardVaultClient.updateUsedLimit(CARD, 650.0)).thenReturn(false);
        databaseSavesTransactions();

        TransactionResponse response = swipe("Zomato", 650);

        assertThat(response.getStatus()).isEqualTo(TransactionStatus.DECLINED);
        assertThat(response.getDeclineReason()).isEqualTo("INSUFFICIENT_LIMIT");
        assertThat(response.getRewardPointsEarned()).isZero();
        verifyNoInteractions(rewardService, spendSummaryService);
    }

    @Test
    void blockedOrUnknownCardIsDeclined() {
        when(cardVaultClient.isCardActive(CARD)).thenReturn(false);
        databaseSavesTransactions();

        TransactionResponse response = swipe("Zomato", 650);

        assertThat(response.getStatus()).isEqualTo(TransactionStatus.DECLINED);
        assertThat(response.getDeclineReason()).isEqualTo("CARD_BLOCKED_OR_NOT_FOUND");
        assertDeclinedWithoutSideEffects();
    }

    @Test
    void spendingAboveTheAvailableLimitIsDeclined() {
        cardHasLimit(100000, 80000);
        databaseSavesTransactions();

        TransactionResponse response = swipe("Amazon", 80000.01);

        assertThat(response.getStatus()).isEqualTo(TransactionStatus.DECLINED);
        assertThat(response.getDeclineReason()).isEqualTo("INSUFFICIENT_LIMIT");
        assertDeclinedWithoutSideEffects();
    }

    @Test
    void nothingIsRecordedWhenTheLimitCannotBeChecked() {
        when(cardVaultClient.isCardActive(CARD)).thenReturn(true);
        when(cardVaultClient.getCardLimitDetails(CARD)).thenThrow(new TransactionException("CardVault is down"));

        assertThatThrownBy(() -> swipe("Zomato", 650)).isInstanceOf(TransactionException.class);

        verify(transactionRepository, never()).save(any());
    }

    // ---------- History ----------

    @Test
    void historyListsEveryTransactionOfTheCard() {
        when(transactionRepository.findByCardNumber(CARD)).thenReturn(List.of(
                Transaction.builder().merchantName("Zomato").build(),
                Transaction.builder().merchantName("Amazon").build()));

        assertThat(transactionService.getHistory(CARD)).extracting(TransactionResponse::getMerchantName)
                .containsExactly("Zomato", "Amazon");
    }

    @Test
    void historyCanBeLimitedToOneMonth() {
        when(transactionRepository.findByCardNumberAndBillingCycle(CARD, "2026-07")).thenReturn(List.of(
                Transaction.builder().merchantName("Zomato").billingCycle("2026-07").build()));

        assertThat(transactionService.getHistoryByCycle(CARD, "2026-07"))
                .extracting(TransactionResponse::getBillingCycle).containsExactly("2026-07");
    }

    // ---------- Helpers ----------

    private TransactionResponse swipe(String merchant, double amount) {
        return transactionService.postTransaction(new TransactionRequest(CARD, merchant, amount));
    }

    private void cardHasLimit(double total, double available) {
        when(cardVaultClient.isCardActive(CARD)).thenReturn(true);
        when(cardVaultClient.getCardLimitDetails(CARD))
                .thenReturn(Map.of("totalLimit", total, "availableLimit", available));
    }

    private void cardVaultAcceptsDeduction(double amount) {
        when(cardVaultClient.updateUsedLimit(CARD, amount)).thenReturn(true);
    }

    private void databaseSavesTransactions() {
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(call -> call.getArgument(0));
    }

    private void assertDeclinedWithoutSideEffects() {
        verify(cardVaultClient, never()).updateUsedLimit(any(), anyDouble());
        verify(cardVaultClient, never()).addRewardPoints(any(), anyInt());
        verifyNoInteractions(rewardService, spendSummaryService);
    }
}

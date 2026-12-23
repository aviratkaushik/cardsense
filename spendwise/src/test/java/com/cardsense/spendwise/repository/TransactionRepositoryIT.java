package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.Transaction;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// Runs the hand-written JPQL queries against a real database (H2)
@DataJpaTest
class TransactionRepositoryIT {

    private static final String CARD = "4111111111111111";

    @Autowired
    private TransactionRepository transactions;

    @BeforeEach
    void storeTransactions() {
        store(CARD, "2026-07", SpendCategory.FOOD, 650, TransactionStatus.SUCCESS);
        store(CARD, "2026-07", SpendCategory.FOOD, 350, TransactionStatus.SUCCESS);
        store(CARD, "2026-07", SpendCategory.TRAVEL, 8500, TransactionStatus.SUCCESS);
        store(CARD, "2026-07", SpendCategory.SHOPPING, 99999, TransactionStatus.DECLINED);
        store(CARD, "2026-06", SpendCategory.FOOD, 111, TransactionStatus.SUCCESS);
        store("4222222222222222", "2026-07", SpendCategory.FOOD, 222, TransactionStatus.SUCCESS);
    }

    @Test
    void totalCountsOnlyThisCardThisMonthAndSuccessfulSpending() {
        assertThat(transactions.getTotalSpend(CARD, "2026-07")).isEqualTo(9500.0);
    }

    @Test
    void totalIsNullWhenNothingWasSpent() {
        assertThat(transactions.getTotalSpend(CARD, "2020-01")).isNull();
    }

    @Test
    void spendingIsGroupedByCategoryWithoutDeclinedTransactions() {
        Map<Object, Object> byCategory = transactions.getSpendByCategory(CARD, "2026-07").stream()
                .collect(Collectors.toMap(row -> row[0], row -> row[1]));

        assertThat(byCategory).isEqualTo(Map.of(SpendCategory.FOOD, 1000.0, SpendCategory.TRAVEL, 8500.0));
    }

    @Test
    void historyIncludesDeclinedTransactions() {
        assertThat(transactions.findByCardNumber(CARD)).hasSize(5);
        assertThat(transactions.findByCardNumberAndBillingCycle(CARD, "2026-07")).hasSize(4);
    }

    private void store(String card, String cycle, SpendCategory category, double amount, TransactionStatus status) {
        transactions.save(Transaction.builder().cardNumber(card).merchantName("Shop").billingCycle(cycle)
                .category(category).amount(amount).status(status).build());
    }
}

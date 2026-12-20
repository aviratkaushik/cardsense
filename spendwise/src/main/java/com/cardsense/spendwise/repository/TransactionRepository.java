package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.Transaction;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByCardNumber(String cardNumber);

    List<Transaction> findByCardNumberAndBillingCycle(String cardNumber, String billingCycle);

    List<Transaction> findByCardNumberAndStatus(String cardNumber, TransactionStatus status);

    // Total spend for a card in a billing cycle
    @Query("SELECT SUM(t.amount) FROM Transaction t " +
            "WHERE t.cardNumber = :cardNumber " +
            "AND t.billingCycle = :cycle " +
            "AND t.status = 'SUCCESS'")
    Double getTotalSpend(
            @Param("cardNumber") String cardNumber,
            @Param("cycle") String cycle);

    // Spend grouped by category for a cycle
    @Query("SELECT t.category, SUM(t.amount) " +
            "FROM Transaction t " +
            "WHERE t.cardNumber = :cardNumber " +
            "AND t.billingCycle = :cycle " +
            "AND t.status = 'SUCCESS' " +
            "GROUP BY t.category")
    List<Object[]> getSpendByCategory(
            @Param("cardNumber") String cardNumber,
            @Param("cycle") String cycle);
}
package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.SpendSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SpendSummaryRepository extends JpaRepository<SpendSummary, Long> {

    Optional<SpendSummary> findByCardNumberAndBillingCycle(String cardNumber, String billingCycle);

    // All summaries for a card across all cycles
    java.util.List<SpendSummary> findByCardNumber(String cardNumber);
}

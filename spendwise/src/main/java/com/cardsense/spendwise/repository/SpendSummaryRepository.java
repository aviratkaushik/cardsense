package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.SpendSummary;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SpendSummaryRepository extends JpaRepository<SpendSummary, Long> {

    Optional<SpendSummary> findByCardNumberAndBillingCycle(String cardNumber, String billingCycle);

    // All summaries for a card across all cycles
    java.util.List<SpendSummary> findByCardNumber(String cardNumber);

    // Same lookup, but locks the row until the current transaction ends, so changes happen one after another
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT x FROM SpendSummary x WHERE x.cardNumber = :cardNumber AND x.billingCycle = :billingCycle")
    Optional<SpendSummary> findByCardAndCycleForUpdate(@Param("cardNumber") String cardNumber, @Param("billingCycle") String billingCycle);
}

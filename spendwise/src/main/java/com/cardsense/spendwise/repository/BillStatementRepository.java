package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.BillStatement;
import com.cardsense.spendwise.enums.BillStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BillStatementRepository extends JpaRepository<BillStatement, Long> {

    Optional<BillStatement> findByCardNumberAndBillingCycle(String cardNumber, String billingCycle);

    List<BillStatement> findByCardNumber(String cardNumber);

    List<BillStatement> findByBillStatus(BillStatus status);

    // Same lookup, but locks the row until the current transaction ends, so changes happen one after another
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT x FROM BillStatement x WHERE x.cardNumber = :cardNumber AND x.billingCycle = :billingCycle")
    Optional<BillStatement> findByCardAndCycleForUpdate(@Param("cardNumber") String cardNumber, @Param("billingCycle") String billingCycle);
}

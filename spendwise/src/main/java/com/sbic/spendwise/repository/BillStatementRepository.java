package com.sbic.spendwise.repository;

import com.sbic.spendwise.entity.BillStatement;
import com.sbic.spendwise.enums.BillStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BillStatementRepository extends JpaRepository<BillStatement, Long> {

    Optional<BillStatement> findByCardNumberAndBillingCycle(String cardNumber, String billingCycle);

    List<BillStatement> findByCardNumber(String cardNumber);

    List<BillStatement> findByBillStatus(BillStatus status);
}

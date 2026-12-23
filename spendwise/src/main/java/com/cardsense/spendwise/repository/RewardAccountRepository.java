package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.RewardAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RewardAccountRepository extends JpaRepository<RewardAccount, Long> {
    Optional<RewardAccount> findByCardNumber(String cardNumber);

    // Same lookup, but locks the row until the current transaction ends, so changes happen one after another
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT x FROM RewardAccount x WHERE x.cardNumber = :cardNumber")
    Optional<RewardAccount> findByCardNumberForUpdate(@Param("cardNumber") String cardNumber);
}

package com.cardsense.spendwise.repository;

import com.cardsense.spendwise.entity.RewardAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RewardAccountRepository extends JpaRepository<RewardAccount, Long> {
    Optional<RewardAccount> findByCardNumber(String cardNumber);
}
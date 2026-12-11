package com.sbic.cardvault.repository;

import com.sbic.cardvault.entity.CreditCard;
import com.sbic.cardvault.enums.CardStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CreditCardRepository extends JpaRepository<CreditCard, Long> {
    Optional<CreditCard> findByCardNumber(String cardNumber);
    List<CreditCard> findByCustomerId(Long customerId);
    List<CreditCard> findByCardStatus(CardStatus cardStatus);
}

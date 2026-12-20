package com.cardsense.cardvault.repository;

import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.enums.CardStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CreditCardRepository extends JpaRepository<CreditCard, Long> {
    Optional<CreditCard> findByCardNumber(String cardNumber);
    List<CreditCard> findByCustomerId(Long customerId);
    List<CreditCard> findByCardStatus(CardStatus cardStatus);
}

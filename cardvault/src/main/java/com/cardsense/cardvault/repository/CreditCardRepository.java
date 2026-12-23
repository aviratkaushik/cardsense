package com.cardsense.cardvault.repository;

import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.enums.CardStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CreditCardRepository extends JpaRepository<CreditCard, Long> {
    Optional<CreditCard> findByCardNumber(String cardNumber);

    // Locks the card's row until the current transaction ends, so changes to one card happen one after another
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CreditCard c WHERE c.cardNumber = :cardNumber")
    Optional<CreditCard> findByCardNumberForUpdate(@Param("cardNumber") String cardNumber);

    List<CreditCard> findByCustomerId(Long customerId);
    List<CreditCard> findByCardStatus(CardStatus cardStatus);
}

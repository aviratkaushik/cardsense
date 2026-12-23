package com.cardsense.cardvault.repository;

import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.entity.Customer;
import com.cardsense.cardvault.enums.CardStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Real database (H2). Every test is rolled back afterwards, so tests cannot affect each other.
@DataJpaTest
class CardVaultDatabaseIT {

    @Autowired
    private CustomerRepository customers;

    @Autowired
    private CreditCardRepository cards;

    @Test
    void customerIsFoundByPanAndAadhaar() {
        customers.saveAndFlush(customer("ABCPK1234R", "123456789012"));

        assertThat(customers.existsByPanNumber("ABCPK1234R")).isTrue();
        assertThat(customers.existsByAadhaarNumber("123456789012")).isTrue();
        assertThat(customers.existsByPanNumber("ZZZZZ9999Z")).isFalse();
    }

    @Test
    void databaseItselfRefusesADuplicatePan() {
        customers.saveAndFlush(customer("ABCPK1234R", "123456789012"));

        assertThatThrownBy(() -> customers.saveAndFlush(customer("ABCPK1234R", "999999999999")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseItselfRefusesADuplicateAadhaar() {
        customers.saveAndFlush(customer("ABCPK1234R", "123456789012"));

        assertThatThrownBy(() -> customers.saveAndFlush(customer("ZZZZZ9999Z", "123456789012")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseItselfRefusesADuplicateCardNumber() {
        Customer owner = customers.saveAndFlush(customer("ABCPK1234R", "123456789012"));
        cards.saveAndFlush(card("4000000000000001", owner));

        assertThatThrownBy(() -> cards.saveAndFlush(card("4000000000000001", owner)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyTheCustomersOwnCardsAreFound() {
        Customer rajesh = customers.saveAndFlush(customer("ABCPK1234R", "123456789012"));
        Customer priya = customers.saveAndFlush(customer("ZZZZZ9999Z", "999999999999"));
        cards.saveAndFlush(card("4000000000000001", rajesh));
        cards.saveAndFlush(card("4000000000000002", rajesh));
        cards.saveAndFlush(card("4000000000000003", priya));

        assertThat(cards.findByCustomerId(rajesh.getId())).extracting(CreditCard::getCardNumber)
                .containsExactlyInAnyOrder("4000000000000001", "4000000000000002");
    }

    private Customer customer(String pan, String aadhaar) {
        return Customer.builder().fullName("Rajesh Kumar").panNumber(pan).aadhaarNumber(aadhaar)
                .monthlyIncome(45000.0).creditScore(760).phone("9876543210").build();
    }

    private CreditCard card(String number, Customer owner) {
        return CreditCard.builder().cardNumber(number).customer(owner).cardStatus(CardStatus.ACTIVE)
                .creditLimit(100000.0).usedLimit(0.0).availableLimit(100000.0).rewardPoints(0).build();
    }
}

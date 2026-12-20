package com.cardsense.cardvault.service;

import com.cardsense.cardvault.dto.request.CardIssueRequest;
import com.cardsense.cardvault.dto.response.CardResponse;
import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.entity.Customer;
import com.cardsense.cardvault.enums.CardStatus;
import com.cardsense.cardvault.enums.CardType;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.exception.ResourceNotFoundException;
import com.cardsense.cardvault.repository.CreditCardRepository;
import com.cardsense.cardvault.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CardServiceTest {

    @Mock private CreditCardRepository cardRepository;
    @Mock private CustomerRepository customerRepository;
    @InjectMocks private CardService cardService;

    @BeforeEach
    void setMultipliers() {
        ReflectionTestUtils.setField(cardService, "excellentMultiplier", 6);
        ReflectionTestUtils.setField(cardService, "goodMultiplier", 4);
        ReflectionTestUtils.setField(cardService, "averageMultiplier", 2);
        ReflectionTestUtils.setField(cardService, "poorMultiplier", 1);
    }

    private CreditCard card(double limit, double used, CardStatus status) {
        Customer owner = Customer.builder().fullName("Rajesh Kumar").build();
        return CreditCard.builder()
                .cardNumber("4111111111111111").customer(owner)
                .cardType(CardType.ELITE).cardStatus(status)
                .creditLimit(limit).usedLimit(used).availableLimit(limit - used)
                .rewardPoints(0).build();
    }

    @ParameterizedTest(name = "score {0} -> limit {1}")
    @CsvSource({"760, 270000", "750, 270000", "700, 180000", "650, 180000",
                "600, 90000", "550, 90000", "500, 45000", "300, 45000"})
    void creditLimitDependsOnScoreBand(int score, double expectedLimit) {
        Customer customer = Customer.builder().id(1L).fullName("Rajesh Kumar")
                .monthlyIncome(45000.0).creditScore(score).build();
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(cardRepository.save(any(CreditCard.class))).thenAnswer(i -> i.getArgument(0));

        CardResponse response = cardService.issueCard(new CardIssueRequest(1L, CardType.ELITE));

        assertThat(response.getCreditLimit()).isEqualTo(expectedLimit);
        assertThat(response.getAvailableLimit()).isEqualTo(expectedLimit);
        assertThat(response.getUsedLimit()).isZero();
        assertThat(response.getCardStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(response.getCardNumber()).hasSize(16).startsWith("4");
    }

    @Test
    void issuingCardForUnknownCustomerFails() {
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cardService.issueCard(new CardIssueRequest(99L, CardType.CLASSIC)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deductReducesAvailableLimit() {
        CreditCard c = card(100000, 0, CardStatus.ACTIVE);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        cardService.updateUsedLimit(c.getCardNumber(), 14350.0);

        assertThat(c.getUsedLimit()).isEqualTo(14350.0);
        assertThat(c.getAvailableLimit()).isEqualTo(85650.0);
    }

    @Test
    void deductBeyondAvailableLimitIsRejected() {
        CreditCard c = card(100000, 95000, CardStatus.ACTIVE);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> cardService.updateUsedLimit(c.getCardNumber(), 10000.0))
                .isInstanceOf(CardOperationException.class);
        verify(cardRepository, never()).save(any());
    }

    @Test
    void restoreGivesBackLimit() {
        CreditCard c = card(100000, 14350, CardStatus.ACTIVE);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        cardService.restoreLimit(c.getCardNumber(), 5000.0);

        assertThat(c.getUsedLimit()).isEqualTo(9350.0);
        assertThat(c.getAvailableLimit()).isEqualTo(90650.0);
    }

    @Test
    void restoreNeverPushesUsedLimitBelowZero() {
        CreditCard c = card(100000, 1000, CardStatus.ACTIVE);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        cardService.restoreLimit(c.getCardNumber(), 5000.0);

        assertThat(c.getUsedLimit()).isZero();
        assertThat(c.getAvailableLimit()).isEqualTo(100000.0);
    }

    @Test
    void restoreRejectsNonPositiveAmount() {
        assertThatThrownBy(() -> cardService.restoreLimit("4111111111111111", 0.0))
                .isInstanceOf(CardOperationException.class);
    }

    @Test
    void blockingAnAlreadyBlockedCardFails() {
        CreditCard c = card(100000, 0, CardStatus.BLOCKED);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> cardService.blockCard(c.getCardNumber()))
                .isInstanceOf(CardOperationException.class);
    }

    @Test
    void unblockingAnActiveCardFails() {
        CreditCard c = card(100000, 0, CardStatus.ACTIVE);
        when(cardRepository.findByCardNumber(c.getCardNumber())).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> cardService.unblockCard(c.getCardNumber()))
                .isInstanceOf(CardOperationException.class);
    }

    @Test
    void blockedOrUnknownCardIsNotActive() {
        CreditCard blocked = card(100000, 0, CardStatus.BLOCKED);
        when(cardRepository.findByCardNumber("blocked")).thenReturn(Optional.of(blocked));
        when(cardRepository.findByCardNumber("missing")).thenReturn(Optional.empty());

        assertThat(cardService.isCardActive("blocked")).isFalse();
        assertThat(cardService.isCardActive("missing")).isFalse();
    }
}

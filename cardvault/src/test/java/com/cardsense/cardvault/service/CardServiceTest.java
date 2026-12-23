package com.cardsense.cardvault.service;

import com.cardsense.cardvault.dto.request.CardIssueRequest;
import com.cardsense.cardvault.dto.response.CardResponse;
import com.cardsense.cardvault.dto.response.LimitResponse;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardServiceTest {

    private static final String CARD_NUMBER = "4111111111111111";

    @Mock
    private CreditCardRepository cardRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private CardService cardService;

    // Spring normally fills these from application.properties, but Spring isn't running here
    @BeforeEach
    void setLimitMultipliers() {
        ReflectionTestUtils.setField(cardService, "excellentMultiplier", 6);
        ReflectionTestUtils.setField(cardService, "goodMultiplier", 4);
        ReflectionTestUtils.setField(cardService, "averageMultiplier", 2);
        ReflectionTestUtils.setField(cardService, "poorMultiplier", 1);
    }

    // ---------- Issuing a card ----------

    @ParameterizedTest(name = "score {0} -> limit {1}")
    @CsvSource({
            "750, 300000",
            "749, 200000",
            "650, 200000",
            "649, 100000",
            "550, 100000",
            "549, 50000"
    })
    void creditLimitIsIncomeTimesTheMultiplierForTheScore(int score, double expectedLimit) {
        customerExists(50000.0, score);
        databaseSavesCards();

        CardResponse card = cardService.issueCard(new CardIssueRequest(1L, CardType.ELITE));

        assertThat(card.getCreditLimit()).isEqualTo(expectedLimit);
    }

    @Test
    void newCardStartsActiveAndUnused() {
        customerExists(50000.0, 760);
        databaseSavesCards();

        CardResponse card = cardService.issueCard(new CardIssueRequest(1L, CardType.ELITE));

        assertThat(card.getCustomerName()).isEqualTo("Rajesh Kumar");
        assertThat(card.getCardType()).isEqualTo(CardType.ELITE);
        assertThat(card.getCardStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(card.getUsedLimit()).isZero();
        assertThat(card.getAvailableLimit()).isEqualTo(card.getCreditLimit());
        assertThat(card.getRewardPoints()).isZero();
        assertThat(card.getCardNumber()).matches("4\\d{15}");
        assertThat(card.getExpiryDate()).isEqualTo(card.getIssueDate().plusYears(5));
    }

    @Test
    void cardIsNotIssuedToAnUnknownCustomer() {
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cardService.issueCard(new CardIssueRequest(99L, CardType.CLASSIC)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(cardRepository, never()).save(any());
    }

    // ---------- Finding cards ----------

    @Test
    void cardIsFoundByItsNumber() {
        cardExists(CardStatus.ACTIVE, 100000, 25000);

        CardResponse card = cardService.getCard(CARD_NUMBER);

        assertThat(card.getCardNumber()).isEqualTo(CARD_NUMBER);
        assertThat(card.getUsedLimit()).isEqualTo(25000.0);
    }

    @Test
    void unknownCardGivesNotFoundError() {
        when(cardRepository.findByCardNumber("0000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cardService.getCard("0000"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("0000");
    }

    @Test
    void unknownCardCannotBeChanged() {
        when(cardRepository.findByCardNumberForUpdate("0000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cardService.blockCard("0000"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void allCardsOfACustomerAreListed() {
        when(cardRepository.findByCustomerId(1L)).thenReturn(List.of(
                card("4000000000000001", CardStatus.ACTIVE, 100000, 0),
                card("4000000000000002", CardStatus.BLOCKED, 50000, 0)));

        List<CardResponse> cards = cardService.getCardsByCustomer(1L);

        assertThat(cards).extracting(CardResponse::getCardNumber)
                .containsExactly("4000000000000001", "4000000000000002");
    }

    // ---------- Blocking and unblocking ----------

    @Test
    void activeCardCanBeBlocked() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 0);
        databaseSavesCards();

        CardResponse response = cardService.blockCard(CARD_NUMBER);

        assertThat(response.getCardStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(card.getLastUpdated()).isNotNull();
        verify(cardRepository).save(card);
    }

    @Test
    void blockedCardCannotBeBlockedAgain() {
        cardExistsForChange(CardStatus.BLOCKED, 100000, 0);

        assertThatThrownBy(() -> cardService.blockCard(CARD_NUMBER))
                .isInstanceOf(CardOperationException.class)
                .hasMessageContaining("already blocked");

        verify(cardRepository, never()).save(any());
    }

    @Test
    void blockedCardCanBeUnblocked() {
        CreditCard card = cardExistsForChange(CardStatus.BLOCKED, 100000, 0);
        databaseSavesCards();

        CardResponse response = cardService.unblockCard(CARD_NUMBER);

        assertThat(response.getCardStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(card.getLastUpdated()).isNotNull();
        verify(cardRepository).save(card);
    }

    @ParameterizedTest
    @EnumSource(value = CardStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "BLOCKED")
    void onlyABlockedCardCanBeUnblocked(CardStatus status) {
        cardExistsForChange(status, 100000, 0);

        assertThatThrownBy(() -> cardService.unblockCard(CARD_NUMBER))
                .isInstanceOf(CardOperationException.class);

        verify(cardRepository, never()).save(any());
    }

    @ParameterizedTest(name = "{0} card active? {1}")
    @CsvSource({"ACTIVE, true", "BLOCKED, false", "CANCELLED, false", "EXPIRED, false"})
    void onlyAnActiveCardCountsAsActive(CardStatus status, boolean expected) {
        cardExists(status, 100000, 0);

        assertThat(cardService.isCardActive(CARD_NUMBER)).isEqualTo(expected);
    }

    @Test
    void unknownCardIsNotActive() {
        when(cardRepository.findByCardNumber("0000")).thenReturn(Optional.empty());

        assertThat(cardService.isCardActive("0000")).isFalse();
    }

    // ---------- Using the limit ----------

    @Test
    void spendingMovesMoneyFromAvailableToUsed() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 20000);

        cardService.updateUsedLimit(CARD_NUMBER, 5000.0);

        assertThat(card.getUsedLimit()).isEqualTo(25000.0);
        assertThat(card.getAvailableLimit()).isEqualTo(75000.0);
        assertThat(card.getCreditLimit()).isEqualTo(100000.0);
        assertThat(card.getLastUpdated()).isNotNull();
        verify(cardRepository).save(card);
    }

    @Test
    void theWholeAvailableLimitCanBeSpent() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 20000);

        cardService.updateUsedLimit(CARD_NUMBER, 80000.0);

        assertThat(card.getAvailableLimit()).isZero();
    }

    @Test
    void spendingMoreThanAvailableIsRejectedAndNothingChanges() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 20000);

        assertThatThrownBy(() -> cardService.updateUsedLimit(CARD_NUMBER, 80000.01))
                .isInstanceOf(CardOperationException.class)
                .hasMessageContaining("Insufficient");

        assertThat(card.getUsedLimit()).isEqualTo(20000.0);
        assertThat(card.getAvailableLimit()).isEqualTo(80000.0);
        verify(cardRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {0.0, -5000.0})
    void spendAmountMustBePositive(Double amount) {
        assertThatThrownBy(() -> cardService.updateUsedLimit(CARD_NUMBER, amount))
                .isInstanceOf(CardOperationException.class)
                .hasMessageContaining("positive");

        verify(cardRepository, never()).save(any());
    }

    // ---------- Giving the limit back ----------

    @Test
    void payingABillGivesTheLimitBack() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 20000);

        cardService.restoreLimit(CARD_NUMBER, 5000.0);

        assertThat(card.getUsedLimit()).isEqualTo(15000.0);
        assertThat(card.getAvailableLimit()).isEqualTo(85000.0);
        assertThat(card.getLastUpdated()).isNotNull();
        verify(cardRepository).save(card);
    }

    @Test
    void restoringTooMuchNeverExceedsTheCreditLimit() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 20000);

        cardService.restoreLimit(CARD_NUMBER, 50000.0);

        assertThat(card.getUsedLimit()).isZero();
        assertThat(card.getAvailableLimit()).isEqualTo(100000.0);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {0.0, -500.0})
    void restoreAmountMustBePositive(Double amount) {
        assertThatThrownBy(() -> cardService.restoreLimit(CARD_NUMBER, amount))
                .isInstanceOf(CardOperationException.class);

        verify(cardRepository, never()).save(any());
    }

    // ---------- Limit details and points ----------

    @ParameterizedTest(name = "{1} of {0} used -> {2}%")
    @CsvSource({
            "100000, 0,      0",
            "100000, 25000,  25",
            "90000,  30000,  33.33",
            "100000, 100000, 100"
    })
    void utilizationIsAPercentageRoundedToTwoDecimals(double limit, double used, double expected) {
        cardExists(CardStatus.ACTIVE, limit, used);

        LimitResponse details = cardService.getLimitDetails(CARD_NUMBER);

        assertThat(details.getUtilizationPercentage()).isEqualTo(expected);
        assertThat(details.getTotalLimit()).isEqualTo(limit);
        assertThat(details.getUsedLimit()).isEqualTo(used);
        assertThat(details.getAvailableLimit()).isEqualTo(limit - used);
    }

    @Test
    void newPointsAreAddedToTheExistingOnes() {
        CreditCard card = cardExistsForChange(CardStatus.ACTIVE, 100000, 0);
        card.setRewardPoints(100);

        cardService.addRewardPoints(CARD_NUMBER, 13);

        assertThat(card.getRewardPoints()).isEqualTo(113);
        verify(cardRepository).save(card);
    }

    // ---------- Helpers ----------

    private CreditCard card(String number, CardStatus status, double limit, double used) {
        return CreditCard.builder()
                .cardNumber(number)
                .customer(Customer.builder().id(1L).fullName("Rajesh Kumar").build())
                .cardType(CardType.CLASSIC)
                .cardStatus(status)
                .creditLimit(limit)
                .usedLimit(used)
                .availableLimit(limit - used)
                .rewardPoints(0)
                .build();
    }

    private CreditCard cardExists(CardStatus status, double limit, double used) {
        CreditCard card = card(CARD_NUMBER, status, limit, used);
        when(cardRepository.findByCardNumber(CARD_NUMBER)).thenReturn(Optional.of(card));
        return card;
    }

    // Changing a card must go through the lookup that locks its row
    private CreditCard cardExistsForChange(CardStatus status, double limit, double used) {
        CreditCard card = card(CARD_NUMBER, status, limit, used);
        when(cardRepository.findByCardNumberForUpdate(CARD_NUMBER)).thenReturn(Optional.of(card));
        return card;
    }

    private void customerExists(double monthlyIncome, int creditScore) {
        Customer customer = Customer.builder().id(1L).fullName("Rajesh Kumar")
                .monthlyIncome(monthlyIncome).creditScore(creditScore).build();
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
    }

    private void databaseSavesCards() {
        when(cardRepository.save(any(CreditCard.class))).thenAnswer(call -> call.getArgument(0));
    }
}

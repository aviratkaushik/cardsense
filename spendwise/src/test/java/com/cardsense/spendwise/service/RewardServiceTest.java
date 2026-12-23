package com.cardsense.spendwise.service;

import com.cardsense.spendwise.dto.response.RewardResponse;
import com.cardsense.spendwise.entity.RewardAccount;
import com.cardsense.spendwise.exception.ResourceNotFoundException;
import com.cardsense.spendwise.repository.RewardAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RewardServiceTest {

    private static final String CARD = "4111111111111111";
    private static final LocalDate TODAY = LocalDate.of(2026, 7, 31);

    @Mock
    private RewardAccountRepository rewardRepository;

    @Captor
    private ArgumentCaptor<RewardAccount> savedAccount;

    private RewardService rewardService;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-07-31T10:00:00Z"), ZoneOffset.UTC);
        rewardService = new RewardService(rewardRepository, clock);
        ReflectionTestUtils.setField(rewardService, "expiryMonths", 12);
    }

    // ---------- Earning points ----------

    @Test
    void firstPointsOpenANewAccount() {
        rewardService.addPoints(CARD, 13);

        verify(rewardRepository).save(savedAccount.capture());
        RewardAccount account = savedAccount.getValue();
        assertThat(account.getCardNumber()).isEqualTo(CARD);
        assertThat(account.getTotalPoints()).isEqualTo(13);
        assertThat(account.getAvailablePoints()).isEqualTo(13);
        assertThat(account.getRedeemedPoints()).isZero();
    }

    @Test
    void laterPointsAreAddedAndTheExpiryDateMovesForward() {
        RewardAccount account = accountExistsForChange(100, LocalDate.of(2026, 9, 1));

        rewardService.addPoints(CARD, 50);

        assertThat(account.getTotalPoints()).isEqualTo(150);
        assertThat(account.getAvailablePoints()).isEqualTo(150);
        assertThat(account.getLastEarnedDate()).isEqualTo(TODAY);
        assertThat(account.getPointsExpiryDate()).isEqualTo(LocalDate.of(2027, 7, 31));
        verify(rewardRepository).save(account);
    }

    // ---------- Viewing points ----------

    @ParameterizedTest(name = "{0} days left -> \"{1}\"")
    @CsvSource({
            "-1, Your points have expired!",
            "0,  Your points have expired!",
            "1,  Urgent: Your 100 points expire in 1 days. Redeem now!",
            "30, Urgent: Your 100 points expire in 30 days. Redeem now!",
            "31, Your 100 points expire in 31 days.",
            "60, Your 100 points expire in 60 days.",
            "61, Your points are valid for 61 more days."
    })
    void warningGetsStrongerAsExpiryGetsCloser(int daysLeft, String expected) {
        accountExists(100, TODAY.plusDays(daysLeft));

        RewardResponse rewards = rewardService.getRewards(CARD);

        assertThat(rewards.getDaysUntilExpiry()).isEqualTo(daysLeft);
        assertThat(rewards.getExpiryWarning()).isEqualTo(expected);
    }

    @Test
    void emptyAccountHasNothingToWarnAbout() {
        accountExists(0, TODAY.plusDays(5));

        assertThat(rewardService.getRewards(CARD).getExpiryWarning()).isEqualTo("No reward points available.");
    }

    @Test
    void onePointIsWorth25Paise() {
        accountExists(286, TODAY.plusDays(100));

        RewardResponse rewards = rewardService.getRewards(CARD);

        assertThat(rewards.getAvailablePoints()).isEqualTo(286);
        assertThat(rewards.getPointsValueInRupees()).isEqualTo(71.5);
    }

    @Test
    void cardWithoutARewardAccountGivesNotFoundError() {
        when(rewardRepository.findByCardNumber("0000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rewardService.getRewards("0000"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("0000");
    }

    // ---------- Helpers ----------

    private RewardAccount accountExists(int points, LocalDate expiryDate) {
        RewardAccount account = account(points, expiryDate);
        when(rewardRepository.findByCardNumber(CARD)).thenReturn(Optional.of(account));
        return account;
    }

    // Adding points must go through the lookup that locks the account
    private RewardAccount accountExistsForChange(int points, LocalDate expiryDate) {
        RewardAccount account = account(points, expiryDate);
        when(rewardRepository.findByCardNumberForUpdate(CARD)).thenReturn(Optional.of(account));
        return account;
    }

    private RewardAccount account(int points, LocalDate expiryDate) {
        return RewardAccount.builder()
                .cardNumber(CARD)
                .totalPoints(points)
                .redeemedPoints(0)
                .availablePoints(points)
                .pointsExpiryDate(expiryDate)
                .build();
    }
}

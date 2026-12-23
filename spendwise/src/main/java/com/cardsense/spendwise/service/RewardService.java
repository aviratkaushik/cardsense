package com.cardsense.spendwise.service;

import com.cardsense.spendwise.dto.response.RewardResponse;
import com.cardsense.spendwise.entity.RewardAccount;
import com.cardsense.spendwise.exception.ResourceNotFoundException;
import com.cardsense.spendwise.repository.RewardAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class RewardService {

    private final RewardAccountRepository rewardRepository;
    private final Clock clock;

    @Value("${spend.reward.expiry.months}")
    private int expiryMonths;

    @Transactional
    public void addPoints(String cardNumber, int points) {
        RewardAccount account = rewardRepository.findByCardNumberForUpdate(cardNumber)
                .orElse(RewardAccount.builder()
                        .cardNumber(cardNumber)
                        .totalPoints(0)
                        .redeemedPoints(0)
                        .availablePoints(0)
                        .build());

        account.setTotalPoints(account.getTotalPoints() + points);
        account.setAvailablePoints(account.getAvailablePoints() + points);
        account.setLastEarnedDate(LocalDate.now(clock));
        account.setPointsExpiryDate(LocalDate.now(clock).plusMonths(expiryMonths));

        rewardRepository.save(account);
    }

    public RewardResponse getRewards(String cardNumber) {
        RewardAccount account = rewardRepository.findByCardNumber(cardNumber)
                .orElseThrow(() -> new ResourceNotFoundException("No reward account for card: " + cardNumber));

        long daysUntilExpiry = ChronoUnit.DAYS.between(LocalDate.now(clock), account.getPointsExpiryDate());

        String warning = buildExpiryWarning(daysUntilExpiry, account.getAvailablePoints());

        // 1 point = ₹0.25
        double valueInRupees = account.getAvailablePoints() * 0.25;

        return RewardResponse.builder()
                .cardNumber(cardNumber)
                .totalPoints(account.getTotalPoints())
                .redeemedPoints(account.getRedeemedPoints())
                .availablePoints(account.getAvailablePoints())
                .pointsExpiryDate(account.getPointsExpiryDate())
                .daysUntilExpiry((int) daysUntilExpiry)
                .expiryWarning(warning)
                .pointsValueInRupees(valueInRupees)
                .build();
    }

    private String buildExpiryWarning(long days, int points) {
        if (points == 0)
            return "No reward points available.";
        if (days <= 0)
            return "Your points have expired!";
        if (days <= 30)
            return "Urgent: Your " + points + " points expire in " + days + " days. Redeem now!";
        if (days <= 60)
            return "Your " + points + " points expire in " + days + " days.";
        return "Your points are valid for " + days + " more days.";
    }
}
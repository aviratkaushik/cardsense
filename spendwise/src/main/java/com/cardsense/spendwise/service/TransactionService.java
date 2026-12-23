package com.cardsense.spendwise.service;

import com.cardsense.spendwise.client.CardVaultClient;
import com.cardsense.spendwise.dto.request.TransactionRequest;
import com.cardsense.spendwise.dto.response.TransactionResponse;
import com.cardsense.spendwise.entity.Transaction;
import com.cardsense.spendwise.enums.TransactionStatus;
import com.cardsense.spendwise.exception.TransactionException;
import com.cardsense.spendwise.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final CardVaultClient cardVaultClient;
    private final HelperService helperService;
    private final SpendSummaryService spendSummaryService;
    private final RewardService rewardService;
    private final Clock clock;

    @Value("${spend.reward.points.per.hundred}")
    private int pointsPerHundred;

    public TransactionResponse postTransaction(TransactionRequest req) {

        // Step 1 — Check if card is active
        if (!cardVaultClient.isCardActive(req.getCardNumber())) {
            return saveDeclined(req, "CARD_BLOCKED_OR_NOT_FOUND");
        }

        // Step 2 — Check available limit
        Map limitDetails = cardVaultClient.getCardLimitDetails(req.getCardNumber());
        Double availableLimit = Double.valueOf(limitDetails.get("availableLimit").toString());
        Double creditLimit = Double.valueOf(limitDetails.get("totalLimit").toString());

        if (availableLimit < req.getAmount()) {
            return saveDeclined(req, "INSUFFICIENT_LIMIT");
        }

        // Step 3 — Auto tag category
        var category = helperService.autoTag(req.getMerchantName());

        // Step 4 — Calculate reward points
        int points = helperService.calculateRewardPoints(req.getAmount(), pointsPerHundred);

        // Step 5 — Take the limit in CardVault BEFORE recording anything.
        // CardVault has the final say: another purchase may have used the limit since step 2.
        if (!cardVaultClient.updateUsedLimit(req.getCardNumber(), req.getAmount())) {
            return saveDeclined(req, "INSUFFICIENT_LIMIT");
        }

        // Step 6 — Save successful transaction
        Transaction saved = saveOrGiveLimitBack(Transaction.builder()
                .cardNumber(req.getCardNumber())
                .merchantName(req.getMerchantName())
                .amount(req.getAmount())
                .category(category)
                .status(TransactionStatus.SUCCESS)
                .transactionTime(LocalDateTime.now(clock))
                .billingCycle(helperService.getCurrentBillingCycle())
                .rewardPointsEarned(points)
                .build());

        // Step 7 — Add reward points in CardVault
        cardVaultClient.addRewardPoints(req.getCardNumber(), points);

        // Step 8 — Update reward account in SpendWise
        retryIfRowWasJustCreated(() -> rewardService.addPoints(req.getCardNumber(), points));

        // Step 9 — Update spend summary
        retryIfRowWasJustCreated(() -> spendSummaryService.updateSummary(
                req.getCardNumber(),
                saved.getBillingCycle(),
                creditLimit,
                availableLimit - req.getAmount()));

        log.info("Transaction success: card={}, amount={}, " + "category={}, points={}",
                req.getCardNumber(), req.getAmount(),
                category, points);

        return mapToResponse(saved);
    }

    // Two first purchases at the same moment both try to create the card's row.
    // The database lets only one through; the other tries again and finds the row there.
    private void retryIfRowWasJustCreated(Runnable update) {
        try {
            update.run();
        } catch (DataIntegrityViolationException alreadyCreated) {
            update.run();
        }
    }

    // If the transaction can't be stored, undo the deduction so the customer doesn't lose limit for nothing
    private Transaction saveOrGiveLimitBack(Transaction transaction) {
        try {
            return transactionRepository.save(transaction);
        } catch (RuntimeException e) {
            cardVaultClient.restoreLimit(transaction.getCardNumber(), transaction.getAmount());
            throw e;
        }
    }

    public List<TransactionResponse> getHistory(String cardNumber) {
        return transactionRepository
                .findByCardNumber(cardNumber)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<TransactionResponse> getHistoryByCycle(String cardNumber, String billingCycle) {
        return transactionRepository
                .findByCardNumberAndBillingCycle(cardNumber, billingCycle)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private TransactionResponse saveDeclined(TransactionRequest req, String reason) {
        Transaction txn = Transaction.builder()
                .cardNumber(req.getCardNumber())
                .merchantName(req.getMerchantName())
                .amount(req.getAmount())
                .category(helperService.autoTag(req.getMerchantName()))
                .status(TransactionStatus.DECLINED)
                .declineReason(reason)
                .transactionTime(LocalDateTime.now(clock))
                .billingCycle(helperService.getCurrentBillingCycle())
                .rewardPointsEarned(0)
                .build();

        log.warn("Transaction declined: card={}, " + "reason={}", req.getCardNumber(), reason);

        return mapToResponse(transactionRepository.save(txn));
    }

    private TransactionResponse mapToResponse(Transaction t) {
        return TransactionResponse.builder()
                .id(t.getId())
                .cardNumber(t.getCardNumber())
                .merchantName(t.getMerchantName())
                .amount(t.getAmount())
                .category(t.getCategory())
                .status(t.getStatus())
                .declineReason(t.getDeclineReason())
                .rewardPointsEarned(t.getRewardPointsEarned())
                .billingCycle(t.getBillingCycle())
                .transactionTime(t.getTransactionTime())
                .build();
    }
}
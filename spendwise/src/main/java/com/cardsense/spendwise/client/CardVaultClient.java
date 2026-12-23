package com.cardsense.spendwise.client;

import com.cardsense.spendwise.exception.TransactionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class CardVaultClient {

    private final RestTemplate restTemplate;

    @Value("${cardvault.base.url}")
    private String cardVaultBaseUrl;

    // Check if card is active
    public boolean isCardActive(String cardNumber) {
        try {
            String url = cardVaultBaseUrl + "/api/cards/" + cardNumber + "/active";
            Boolean result = restTemplate.getForObject(url, Boolean.class);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.error("CardVault unreachable: {}", e.getMessage());
            // Failsafe - if CardVault is down,
            // block the transaction
            return false;
        }
    }

    // Get credit limit details
    public Map getCardLimitDetails(String cardNumber) {
        try {
            String url = cardVaultBaseUrl + "/api/cards/" + cardNumber + "/limit";
            return restTemplate.getForObject(url, Map.class);
        } catch (Exception e) {
            log.error("CardVault unreachable: {}", e.getMessage());
            throw new TransactionException("Unable to verify card limit. " + "Please try again.");
        }
    }

    // Deduct from available limit.
    // Returns false if CardVault refused (not enough limit left); throws if we couldn't get an answer.
    public boolean updateUsedLimit(String cardNumber, Double amount) {
        try {
            String url = cardVaultBaseUrl + "/api/cards/" + cardNumber + "/limit/deduct?amount=" + amount;
            restTemplate.put(url, null);
            return true;
        } catch (HttpClientErrorException.BadRequest e) {
            log.warn("CardVault refused the deduction: {}", e.getMessage());
            return false;
        } catch (Exception e) {
            log.error("Failed to update limit: {}", e.getMessage());
            throw new TransactionException("Failed to update card limit.");
        }
    }

    // Give back credit limit after a bill payment
    public void restoreLimit(String cardNumber, Double amount) {
        try {
            String url = cardVaultBaseUrl + "/api/cards/" + cardNumber + "/limit/restore?amount=" + amount;
            restTemplate.put(url, null);
            log.info("Limit restored: card={}, amount={}", cardNumber, amount);
        } catch (Exception e) {
            log.error("Failed to restore limit: {}", e.getMessage());
            // Payment is not recorded unless the limit is restored,
            // so both services stay consistent
            throw new TransactionException("Unable to process payment right now. Please try again.");
        }
    }

    // Add reward points to card
    public void addRewardPoints(String cardNumber, int points) {
        try {
            String url = cardVaultBaseUrl + "/api/cards/" + cardNumber + "/rewards/add?points=" + points;
            restTemplate.put(url, null);
        } catch (Exception e) {
            log.error("Failed to add reward points: {}", e.getMessage());
            // Non-critical - don't block transaction
            // if points update fails
        }
    }
}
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
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CardService {

    private final CreditCardRepository cardRepository;
    private final CustomerRepository customerRepository;

    @Value("${card.limit.multiplier.excellent}")
    private int excellentMultiplier;

    @Value("${card.limit.multiplier.good}")
    private int goodMultiplier;

    @Value("${card.limit.multiplier.average}")
    private int averageMultiplier;

    @Value("${card.limit.multiplier.poor}")
    private int poorMultiplier;

    public CardResponse issueCard(CardIssueRequest req) {
        Customer customer = customerRepository.findById(req.getCustomerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

        double limit = calculateLimit(customer.getMonthlyIncome(), customer.getCreditScore());

        CreditCard card = CreditCard.builder()
                .cardNumber(generateCardNumber())
                .customer(customer)
                .cardType(req.getCardType())
                .cardStatus(CardStatus.ACTIVE)
                .creditLimit(limit)
                .usedLimit(0.0)
                .availableLimit(limit)
                .rewardPoints(0)
                .issueDate(LocalDate.now())
                .expiryDate(LocalDate.now().plusYears(5))
                .lastUpdated(LocalDateTime.now())
                .build();

        return mapToResponse(cardRepository.save(card));
    }

    public CardResponse getCard(String cardNumber) {
        return mapToResponse(findCard(cardNumber));
    }

    public List<CardResponse> getCardsByCustomer(Long customerId) {
        return cardRepository.findByCustomerId(customerId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CardResponse blockCard(String cardNumber) {
        CreditCard card = findCardForUpdate(cardNumber);
        if (card.getCardStatus() == CardStatus.BLOCKED) {
            throw new CardOperationException("Card is already blocked");
        }
        card.setCardStatus(CardStatus.BLOCKED);
        card.setLastUpdated(LocalDateTime.now());
        return mapToResponse(cardRepository.save(card));
    }

    @Transactional
    public CardResponse unblockCard(String cardNumber) {
        CreditCard card = findCardForUpdate(cardNumber);
        if (card.getCardStatus() != CardStatus.BLOCKED) {
            throw new CardOperationException("Card is not blocked");
        }
        card.setCardStatus(CardStatus.ACTIVE);
        card.setLastUpdated(LocalDateTime.now());
        return mapToResponse(cardRepository.save(card));
    }

    public LimitResponse getLimitDetails(String cardNumber) {
        CreditCard card = findCard(cardNumber);
        double utilization = (card.getUsedLimit() / card.getCreditLimit()) * 100;

        return LimitResponse.builder()
                .cardNumber(cardNumber)
                .totalLimit(card.getCreditLimit())
                .usedLimit(card.getUsedLimit())
                .availableLimit(card.getAvailableLimit())
                .utilizationPercentage(Math.round(utilization * 100.0) / 100.0)
                .build();
    }

    // Called by SpendWise via REST
    public boolean isCardActive(String cardNumber) {
        return cardRepository
                .findByCardNumber(cardNumber)
                .map(c -> c.getCardStatus() == CardStatus.ACTIVE)
                .orElse(false);
    }

    @Transactional
    public void updateUsedLimit(String cardNumber, Double amount) {
        if (amount == null || amount <= 0) {
            throw new CardOperationException("Spend amount must be positive");
        }
        CreditCard card = findCardForUpdate(cardNumber);
        if (card.getAvailableLimit() < amount) {
            throw new CardOperationException("Insufficient credit limit");
        }
        card.setUsedLimit(card.getUsedLimit() + amount);
        card.setAvailableLimit(card.getAvailableLimit() - amount);
        card.setLastUpdated(LocalDateTime.now());
        cardRepository.save(card);
    }

    @Transactional
    public void addRewardPoints(String cardNumber, int points) {
        CreditCard card = findCardForUpdate(cardNumber);
        card.setRewardPoints(card.getRewardPoints() + points);
        cardRepository.save(card);
    }

    // Called by SpendWise when a bill payment is recorded
    @Transactional
    public void restoreLimit(String cardNumber, Double amount) {
        if (amount == null || amount <= 0) {
            throw new CardOperationException("Restore amount must be positive");
        }
        CreditCard card = findCardForUpdate(cardNumber);
        double newUsed = Math.max(0, card.getUsedLimit() - amount);
        card.setUsedLimit(newUsed);
        card.setAvailableLimit(card.getCreditLimit() - newUsed);
        card.setLastUpdated(LocalDateTime.now());
        cardRepository.save(card);
    }

    private double calculateLimit(double income, int score) {
        int multiplier;
        if (score >= 750) multiplier = excellentMultiplier;
        else if (score >= 650) multiplier = goodMultiplier;
        else if (score >= 550) multiplier = averageMultiplier;
        else multiplier = poorMultiplier;
        return income * multiplier;
    }

    private String generateCardNumber() {
        Random random = new Random();
        StringBuilder sb = new StringBuilder("4");
        for (int i = 0; i < 15; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }

    private CreditCard findCard(String cardNumber) {
        return cardRepository.findByCardNumber(cardNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Card not found: " + cardNumber));
    }

    // Use this instead of findCard whenever the card is about to be changed
    private CreditCard findCardForUpdate(String cardNumber) {
        return cardRepository.findByCardNumberForUpdate(cardNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Card not found: " + cardNumber));
    }

    private CardResponse mapToResponse(CreditCard c) {
        return CardResponse.builder()
                .id(c.getId())
                .cardNumber(c.getCardNumber())
                .customerName(c.getCustomer().getFullName())
                .cardType(c.getCardType())
                .cardStatus(c.getCardStatus())
                .creditLimit(c.getCreditLimit())
                .usedLimit(c.getUsedLimit())
                .availableLimit(c.getAvailableLimit())
                .rewardPoints(c.getRewardPoints())
                .issueDate(c.getIssueDate())
                .expiryDate(c.getExpiryDate())
                .build();
    }
}
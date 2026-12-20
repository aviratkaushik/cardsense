package com.cardsense.cardvault.controller;

import com.cardsense.cardvault.dto.request.CardIssueRequest;
import com.cardsense.cardvault.dto.response.*;
import com.cardsense.cardvault.service.CardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
public class CardController {

    private final CardService cardService;

    @PostMapping("/issue")
    public ResponseEntity<CardResponse> issue(@Valid @RequestBody CardIssueRequest req) {
        return ResponseEntity.ok(cardService.issueCard(req));
    }

    @GetMapping("/{cardNumber}")
    public ResponseEntity<CardResponse> get(@PathVariable String cardNumber) {
        return ResponseEntity.ok(cardService.getCard(cardNumber));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<List<CardResponse>> byCustomer(@PathVariable Long customerId) {
        return ResponseEntity.ok(cardService.getCardsByCustomer(customerId));
    }

    @PutMapping("/{cardNumber}/block")
    public ResponseEntity<CardResponse> block(@PathVariable String cardNumber) {
        return ResponseEntity.ok(cardService.blockCard(cardNumber));
    }

    @PutMapping("/{cardNumber}/unblock")
    public ResponseEntity<CardResponse> unblock(@PathVariable String cardNumber) {
        return ResponseEntity.ok(cardService.unblockCard(cardNumber));
    }

    @GetMapping("/{cardNumber}/limit")
    public ResponseEntity<LimitResponse> limit(@PathVariable String cardNumber) {
        return ResponseEntity.ok(cardService.getLimitDetails(cardNumber));
    }

    // Internal endpoint - called by SpendWise
    @GetMapping("/{cardNumber}/active")
    public ResponseEntity<Boolean> isActive(@PathVariable String cardNumber) {
        return ResponseEntity.ok(cardService.isCardActive(cardNumber));
    }

    @PutMapping("/{cardNumber}/limit/deduct")
    public ResponseEntity<Void> deductLimit(@PathVariable String cardNumber, @RequestParam Double amount) {
        cardService.updateUsedLimit(cardNumber, amount);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{cardNumber}/limit/restore")
    public ResponseEntity<Void> restoreLimit(@PathVariable String cardNumber, @RequestParam Double amount) {
        cardService.restoreLimit(cardNumber, amount);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{cardNumber}/rewards/add")
    public ResponseEntity<Void> addPoints(@PathVariable String cardNumber, @RequestParam int points) {
        cardService.addRewardPoints(cardNumber, points);
        return ResponseEntity.ok().build();
    }
}

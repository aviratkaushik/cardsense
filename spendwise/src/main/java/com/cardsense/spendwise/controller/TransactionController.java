package com.cardsense.spendwise.controller;

import com.cardsense.spendwise.dto.request.TransactionRequest;
import com.cardsense.spendwise.dto.response.TransactionResponse;
import com.cardsense.spendwise.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping
    public ResponseEntity<TransactionResponse> post(@Valid @RequestBody TransactionRequest req) {
        return ResponseEntity.ok(transactionService.postTransaction(req));
    }

    @GetMapping("/card/{cardNumber}")
    public ResponseEntity<List<TransactionResponse>>
    history(@PathVariable String cardNumber) {
        return ResponseEntity.ok(transactionService.getHistory(cardNumber));
    }

    @GetMapping("/card/{cardNumber}/cycle/{billingCycle}")
    public ResponseEntity<List<TransactionResponse>>
    byCycle(@PathVariable String cardNumber, @PathVariable String billingCycle) {
        return ResponseEntity.ok(transactionService.getHistoryByCycle(cardNumber, billingCycle));
    }
}
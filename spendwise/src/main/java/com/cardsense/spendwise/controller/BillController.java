package com.cardsense.spendwise.controller;

import com.cardsense.spendwise.dto.request.BillPaymentRequest;
import com.cardsense.spendwise.dto.response.BillResponse;
import com.cardsense.spendwise.service.BillService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/bills")
@RequiredArgsConstructor
public class BillController {

    private final BillService billService;

    @PostMapping("/generate/{cardNumber}/{billingCycle}")
    public ResponseEntity<BillResponse> generate(@PathVariable String cardNumber, @PathVariable String billingCycle) {
        return ResponseEntity.ok(billService.generateBill(cardNumber, billingCycle));
    }

    @PostMapping("/pay")
    public ResponseEntity<BillResponse> pay(@Valid @RequestBody BillPaymentRequest req) {
        return ResponseEntity.ok(billService.payBill(req));
    }

    @GetMapping("/{cardNumber}/{billingCycle}")
    public ResponseEntity<BillResponse> get(@PathVariable String cardNumber, @PathVariable String billingCycle) {
        return ResponseEntity.ok(billService.getBill(cardNumber, billingCycle));
    }

    @GetMapping("/{cardNumber}/all")
    public ResponseEntity<List<BillResponse>> all(@PathVariable String cardNumber) {
        return ResponseEntity.ok(billService.getAllBills(cardNumber));
    }
}
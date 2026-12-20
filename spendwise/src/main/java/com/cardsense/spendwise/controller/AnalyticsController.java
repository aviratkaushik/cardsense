package com.cardsense.spendwise.controller;

import com.cardsense.spendwise.dto.response.SpendAnalyticsResponse;
import com.cardsense.spendwise.service.SpendSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final SpendSummaryService summaryService;

    @GetMapping("/{cardNumber}/{billingCycle}")
    public ResponseEntity<SpendAnalyticsResponse>
    analytics(@PathVariable String cardNumber, @PathVariable String billingCycle) {
        return ResponseEntity.ok(summaryService.getAnalytics(cardNumber, billingCycle));
    }
}
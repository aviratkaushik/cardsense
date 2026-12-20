package com.cardsense.spendwise.controller;

import com.cardsense.spendwise.dto.response.RewardResponse;
import com.cardsense.spendwise.service.RewardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rewards")
@RequiredArgsConstructor
public class RewardController {

    private final RewardService rewardService;

    @GetMapping("/{cardNumber}")
    public ResponseEntity<RewardResponse> get(@PathVariable String cardNumber) {
        return ResponseEntity.ok(rewardService.getRewards(cardNumber));
    }
}
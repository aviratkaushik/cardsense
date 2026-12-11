package com.sbic.spendwise.controller;

import com.sbic.spendwise.dto.response.RewardResponse;
import com.sbic.spendwise.service.RewardService;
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
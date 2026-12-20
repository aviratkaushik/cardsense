package com.cardsense.cardvault.controller;

import com.cardsense.cardvault.dto.request.CustomerRequest;
import com.cardsense.cardvault.dto.response.CustomerResponse;
import com.cardsense.cardvault.service.CustomerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    public ResponseEntity<CustomerResponse> register(@Valid @RequestBody CustomerRequest req) {
        return ResponseEntity.ok(customerService.registerCustomer(req));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(customerService.getCustomer(id));
    }
}

package com.cardsense.cardvault.service;

import com.cardsense.cardvault.dto.request.CustomerRequest;
import com.cardsense.cardvault.dto.response.CustomerResponse;
import com.cardsense.cardvault.entity.Customer;
import com.cardsense.cardvault.enums.CreditScoreBand;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.exception.ResourceNotFoundException;
import com.cardsense.cardvault.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerResponse registerCustomer(CustomerRequest req) {

        if (customerRepository.existsByPanNumber(req.getPanNumber())) {
            throw new CardOperationException("Customer with this PAN already exists");
        }

        if (customerRepository.existsByAadhaarNumber(req.getAadhaarNumber())) {
            throw new CardOperationException("Customer with this Aadhaar already exists");
        }

        Customer customer = Customer.builder()
                .fullName(req.getFullName())
                .panNumber(req.getPanNumber())
                .aadhaarNumber(req.getAadhaarNumber())
                .monthlyIncome(req.getMonthlyIncome())
                .creditScore(req.getCreditScore())
                .creditScoreBand(resolveCreditBand(req.getCreditScore()))
                .phone(req.getPhone())
                .email(req.getEmail())
                .kycVerified(true)
                .build();

        Customer saved = customerRepository.save(customer);
        return mapToResponse(saved);
    }

    public CustomerResponse getCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + id));
        return mapToResponse(customer);
    }

    private CreditScoreBand resolveCreditBand(int score) {
        if (score >= 750) return CreditScoreBand.EXCELLENT;
        if (score >= 650) return CreditScoreBand.GOOD;
        if (score >= 550) return CreditScoreBand.AVERAGE;
        return CreditScoreBand.POOR;
    }

    private CustomerResponse mapToResponse(Customer c) {
        return CustomerResponse.builder()
                .id(c.getId())
                .fullName(c.getFullName())
                .panNumber(c.getPanNumber())
                .monthlyIncome(c.getMonthlyIncome())
                .creditScore(c.getCreditScore())
                .creditScoreBand(c.getCreditScoreBand())
                .phone(c.getPhone())
                .email(c.getEmail())
                .kycVerified(c.getKycVerified())
                .build();
    }
}
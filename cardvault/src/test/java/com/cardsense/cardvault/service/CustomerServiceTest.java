package com.cardsense.cardvault.service;

import com.cardsense.cardvault.dto.request.CustomerRequest;
import com.cardsense.cardvault.dto.response.CustomerResponse;
import com.cardsense.cardvault.entity.Customer;
import com.cardsense.cardvault.enums.CreditScoreBand;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.exception.ResourceNotFoundException;
import com.cardsense.cardvault.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    private static final String PAN = "ABCPK1234R";
    private static final String AADHAAR = "123456789012";

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private CustomerService customerService;

    @Captor
    private ArgumentCaptor<Customer> savedCustomer;

    // ---------- Registering a customer ----------

    @Test
    void newCustomerIsSavedWithAllDetails() {
        // Arrange
        databaseSavesCustomerWithId(1L);

        // Act
        customerService.registerCustomer(requestWithScore(760));

        // Assert: look at the exact object that was handed to the database
        verify(customerRepository).save(savedCustomer.capture());
        Customer customer = savedCustomer.getValue();
        assertThat(customer.getFullName()).isEqualTo("Rajesh Kumar");
        assertThat(customer.getPanNumber()).isEqualTo(PAN);
        assertThat(customer.getAadhaarNumber()).isEqualTo(AADHAAR);
        assertThat(customer.getMonthlyIncome()).isEqualTo(45000.0);
        assertThat(customer.getCreditScore()).isEqualTo(760);
        assertThat(customer.getPhone()).isEqualTo("9876543210");
        assertThat(customer.getEmail()).isEqualTo("rajesh@email.com");
        assertThat(customer.getKycVerified()).isTrue();
    }

    @Test
    void registrationReturnsTheIdGivenByTheDatabase() {
        databaseSavesCustomerWithId(42L);

        CustomerResponse response = customerService.registerCustomer(requestWithScore(760));

        assertThat(response.getId()).isEqualTo(42L);
        assertThat(response.getFullName()).isEqualTo("Rajesh Kumar");
    }

    @ParameterizedTest(name = "score {0} -> {1}")
    @CsvSource({
            "900, EXCELLENT",
            "750, EXCELLENT",
            "749, GOOD",
            "650, GOOD",
            "649, AVERAGE",
            "550, AVERAGE",
            "549, POOR",
            "300, POOR"
    })
    void creditScoreDecidesTheBand(int score, CreditScoreBand expected) {
        databaseSavesCustomerWithId(1L);

        CustomerResponse response = customerService.registerCustomer(requestWithScore(score));

        assertThat(response.getCreditScoreBand()).isEqualTo(expected);
    }

    @Test
    void duplicatePanIsRejectedAndNothingIsSaved() {
        when(customerRepository.existsByPanNumber(PAN)).thenReturn(true);

        assertThatThrownBy(() -> customerService.registerCustomer(requestWithScore(760)))
                .isInstanceOf(CardOperationException.class)
                .hasMessageContaining("PAN");

        verify(customerRepository, never()).save(any());
    }

    @Test
    void duplicateAadhaarIsRejectedAndNothingIsSaved() {
        when(customerRepository.existsByAadhaarNumber(AADHAAR)).thenReturn(true);

        assertThatThrownBy(() -> customerService.registerCustomer(requestWithScore(760)))
                .isInstanceOf(CardOperationException.class)
                .hasMessageContaining("Aadhaar");

        verify(customerRepository, never()).save(any());
    }

    // ---------- Finding a customer ----------

    @Test
    void existingCustomerIsReturned() {
        Customer stored = Customer.builder()
                .id(7L)
                .fullName("Priya Sharma")
                .panNumber(PAN)
                .monthlyIncome(60000.0)
                .creditScore(700)
                .creditScoreBand(CreditScoreBand.GOOD)
                .phone("9123456780")
                .email("priya@email.com")
                .kycVerified(true)
                .build();
        when(customerRepository.findById(7L)).thenReturn(Optional.of(stored));

        CustomerResponse response = customerService.getCustomer(7L);

        assertThat(response).isEqualTo(CustomerResponse.builder()
                .id(7L)
                .fullName("Priya Sharma")
                .panNumber(PAN)
                .monthlyIncome(60000.0)
                .creditScore(700)
                .creditScoreBand(CreditScoreBand.GOOD)
                .phone("9123456780")
                .email("priya@email.com")
                .kycVerified(true)
                .build());
    }

    @Test
    void unknownCustomerGivesNotFoundError() {
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.getCustomer(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    // ---------- Helpers ----------

    private CustomerRequest requestWithScore(int creditScore) {
        return new CustomerRequest("Rajesh Kumar", PAN, AADHAAR, 45000.0,
                creditScore, "9876543210", "rajesh@email.com");
    }

    // A real database fills in the id when it saves a row, so the fake one does too
    private void databaseSavesCustomerWithId(Long id) {
        when(customerRepository.save(any(Customer.class))).thenAnswer(call -> {
            Customer customer = call.getArgument(0);
            customer.setId(id);
            return customer;
        });
    }
}

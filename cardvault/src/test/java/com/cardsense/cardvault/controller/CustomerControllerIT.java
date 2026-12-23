package com.cardsense.cardvault.controller;

import com.cardsense.cardvault.dto.request.CustomerRequest;
import com.cardsense.cardvault.dto.response.CustomerResponse;
import com.cardsense.cardvault.enums.CreditScoreBand;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.exception.ResourceNotFoundException;
import com.cardsense.cardvault.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Real web layer (URLs, JSON, validation, status codes) with a fake service behind it
@WebMvcTest(CustomerController.class)
class CustomerControllerIT {

    private static final String VALID_CUSTOMER = """
            {"fullName":"Rajesh Kumar","panNumber":"ABCPK1234R","aadhaarNumber":"123456789012",
             "monthlyIncome":45000,"creditScore":760,"phone":"9876543210","email":"rajesh@email.com"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CustomerService customerService;

    @Test
    void validCustomerIsRegistered() throws Exception {
        when(customerService.registerCustomer(any())).thenReturn(CustomerResponse.builder()
                .id(1L).fullName("Rajesh Kumar").creditScoreBand(CreditScoreBand.EXCELLENT).build());

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(VALID_CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.creditScoreBand").value("EXCELLENT"))
                .andExpect(jsonPath("$.aadhaarNumber").doesNotExist());

        verify(customerService).registerCustomer(new CustomerRequest("Rajesh Kumar", "ABCPK1234R",
                "123456789012", 45000.0, 760, "9876543210", "rajesh@email.com"));
    }

    @ParameterizedTest(name = "{0} = {2} is rejected")
    @CsvSource(delimiter = '|', value = {
            "fullName      | \"Rajesh Kumar\"     | \"\"",
            "panNumber     | \"ABCPK1234R\"       | \"abcpk1234r\"",
            "panNumber     | \"ABCPK1234R\"       | \"ABCPK1234\"",
            "aadhaarNumber | \"123456789012\"     | \"12345678901\"",
            "monthlyIncome | 45000                | 9999",
            "creditScore   | 760                  | 299",
            "creditScore   | 760                  | 901",
            "phone         | \"9876543210\"       | \"98765\"",
            "email         | \"rajesh@email.com\" | \"rajesh\""
    })
    void invalidFieldIsRejectedByName(String field, String validValue, String invalidValue) throws Exception {
        String body = VALID_CUSTOMER.replace(validValue, invalidValue);

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$." + field).exists());

        verifyNoInteractions(customerService);
    }

    @Test
    void brokenRuleGives400WithTheReason() throws Exception {
        when(customerService.registerCustomer(any()))
                .thenThrow(new CardOperationException("Customer with this PAN already exists"));

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(VALID_CUSTOMER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Customer with this PAN already exists"));
    }

    @Test
    void unknownCustomerGives404() throws Exception {
        when(customerService.getCustomer(99L)).thenThrow(new ResourceNotFoundException("Customer not found with id: 99"));

        mvc.perform(get("/api/customers/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Customer not found with id: 99"));
    }

    @Test
    void unreadableRequestsGive400() throws Exception {
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/customers/abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unexpectedErrorGives500WithoutLeakingDetails() throws Exception {
        when(customerService.getCustomer(1L)).thenThrow(new IllegalStateException("password=secret at db-host"));

        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("secret"))));
    }
}

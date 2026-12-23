package com.cardsense.spendwise.controller;

import com.cardsense.spendwise.dto.request.BillPaymentRequest;
import com.cardsense.spendwise.dto.request.TransactionRequest;
import com.cardsense.spendwise.dto.response.BillResponse;
import com.cardsense.spendwise.dto.response.RewardResponse;
import com.cardsense.spendwise.dto.response.SpendAnalyticsResponse;
import com.cardsense.spendwise.dto.response.TransactionResponse;
import com.cardsense.spendwise.enums.BillStatus;
import com.cardsense.spendwise.enums.SpendCategory;
import com.cardsense.spendwise.enums.TransactionStatus;
import com.cardsense.spendwise.exception.ResourceNotFoundException;
import com.cardsense.spendwise.exception.TransactionException;
import com.cardsense.spendwise.service.BillService;
import com.cardsense.spendwise.service.RewardService;
import com.cardsense.spendwise.service.SpendSummaryService;
import com.cardsense.spendwise.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Real web layer for all four controllers, with fake services behind them
@WebMvcTest
class SpendWiseControllersIT {

    private static final String CARD = "4111111111111111";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TransactionService transactionService;

    @MockitoBean
    private SpendSummaryService spendSummaryService;

    @MockitoBean
    private BillService billService;

    @MockitoBean
    private RewardService rewardService;

    // ---------- Transactions ----------

    @Test
    void transactionIsPosted() throws Exception {
        when(transactionService.postTransaction(new TransactionRequest(CARD, "Zomato", 650.0))).thenReturn(
                TransactionResponse.builder().status(TransactionStatus.SUCCESS).category(SpendCategory.FOOD).build());

        mvc.perform(post("/api/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"" + CARD + "\",\"merchantName\":\"Zomato\",\"amount\":650}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.category").value("FOOD"));
    }

    @ParameterizedTest(name = "{0} is required and must be valid")
    @CsvSource(delimiter = '|', value = {
            "cardNumber   | {\"cardNumber\":\"\",\"merchantName\":\"Zomato\",\"amount\":650}",
            "merchantName | {\"cardNumber\":\"4111\",\"amount\":650}",
            "amount       | {\"cardNumber\":\"4111\",\"merchantName\":\"Zomato\",\"amount\":0.5}",
            "amount       | {\"cardNumber\":\"4111\",\"merchantName\":\"Zomato\",\"amount\":-650}",
            "amount       | {\"cardNumber\":\"4111\",\"merchantName\":\"Zomato\"}"
    })
    void invalidTransactionIsRejectedByFieldName(String field, String body) throws Exception {
        mvc.perform(post("/api/transactions").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$." + field).exists());

        verifyNoInteractions(transactionService);
    }

    @Test
    void historyIsReturnedInFullOrForOneMonth() throws Exception {
        TransactionResponse transaction = TransactionResponse.builder().merchantName("Zomato").build();
        when(transactionService.getHistory(CARD)).thenReturn(List.of(transaction, transaction));
        when(transactionService.getHistoryByCycle(CARD, "2026-07")).thenReturn(List.of(transaction));

        mvc.perform(get("/api/transactions/card/" + CARD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/transactions/card/" + CARD + "/cycle/2026-07")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    // ---------- Bills ----------

    @Test
    void billIsGeneratedAndPaid() throws Exception {
        when(billService.generateBill(CARD, "2026-07"))
                .thenReturn(BillResponse.builder().billStatus(BillStatus.GENERATED).build());
        when(billService.payBill(new BillPaymentRequest(CARD, "2026-07", 5000.0)))
                .thenReturn(BillResponse.builder().billStatus(BillStatus.PARTIALLY_PAID).build());

        mvc.perform(post("/api/bills/generate/" + CARD + "/2026-07")).andExpect(status().isOk())
                .andExpect(jsonPath("$.billStatus").value("GENERATED"));
        mvc.perform(post("/api/bills/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"" + CARD + "\",\"billingCycle\":\"2026-07\",\"amountPaid\":5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billStatus").value("PARTIALLY_PAID"));
    }

    @Test
    void theWordAllIsNotMistakenForAMonth() throws Exception {
        when(billService.getAllBills(CARD)).thenReturn(List.of(BillResponse.builder().build()));
        when(billService.getBill(CARD, "2026-07")).thenReturn(BillResponse.builder().billingCycle("2026-07").build());

        mvc.perform(get("/api/bills/" + CARD + "/all")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/bills/" + CARD + "/2026-07")).andExpect(status().isOk())
                .andExpect(jsonPath("$.billingCycle").value("2026-07"));
    }

    @Test
    void refusedPaymentGives400WithTheReason() throws Exception {
        when(billService.payBill(new BillPaymentRequest(CARD, "2026-07", 9400.0)))
                .thenThrow(new TransactionException("Payment exceeds remaining due"));

        mvc.perform(post("/api/bills/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"" + CARD + "\",\"billingCycle\":\"2026-07\",\"amountPaid\":9400}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Payment exceeds remaining due"));
    }

    // ---------- Analytics and rewards ----------

    @Test
    void analyticsAndRewardsAreReturned() throws Exception {
        when(spendSummaryService.getAnalytics(CARD, "2026-07")).thenReturn(SpendAnalyticsResponse.builder()
                .spendByCategory(Map.of(SpendCategory.FOOD, 650.0)).build());
        when(rewardService.getRewards(CARD)).thenReturn(RewardResponse.builder().availablePoints(286).build());

        mvc.perform(get("/api/analytics/" + CARD + "/2026-07")).andExpect(status().isOk())
                .andExpect(jsonPath("$.spendByCategory.FOOD").value(650.0));
        mvc.perform(get("/api/rewards/" + CARD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.availablePoints").value(286));
    }

    // ---------- Errors ----------

    @Test
    void missingDataGives404() throws Exception {
        when(rewardService.getRewards("0000")).thenThrow(new ResourceNotFoundException("No reward account"));

        mvc.perform(get("/api/rewards/0000")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No reward account"));
    }

    @Test
    void unreadableJsonGives400() throws Exception {
        mvc.perform(post("/api/transactions").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unexpectedErrorGives500WithoutLeakingDetails() throws Exception {
        when(rewardService.getRewards(CARD)).thenThrow(new IllegalStateException("password=secret at db-host"));

        mvc.perform(get("/api/rewards/" + CARD))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("secret"))));
    }
}

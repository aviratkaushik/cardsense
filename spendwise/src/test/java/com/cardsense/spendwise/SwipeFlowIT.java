package com.cardsense.spendwise;

import com.cardsense.spendwise.entity.Transaction;
import com.cardsense.spendwise.enums.TransactionStatus;
import com.cardsense.spendwise.repository.BillStatementRepository;
import com.cardsense.spendwise.repository.RewardAccountRepository;
import com.cardsense.spendwise.repository.SpendSummaryRepository;
import com.cardsense.spendwise.repository.TransactionRepository;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.YearMonth;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole of SpendWise, with its real database. Only CardVault is pretend.
@SpringBootTest
@AutoConfigureMockMvc
class SwipeFlowIT {

    private static final String CARD = "4111111111111111";
    private static final String DEDUCT = "/api/cards/.*/limit/deduct";

    @RegisterExtension
    static WireMockExtension cardVault = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void useThePretendCardVault(DynamicPropertyRegistry registry) {
        registry.add("cardvault.base.url", cardVault::baseUrl);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TransactionRepository transactions;

    @Autowired
    private RewardAccountRepository rewards;

    @Autowired
    private SpendSummaryRepository summaries;

    @Autowired
    private BillStatementRepository bills;

    @BeforeEach
    void startCleanWithAWorkingCardVault() {
        transactions.deleteAll();
        rewards.deleteAll();
        summaries.deleteAll();
        bills.deleteAll();
        cardVault.stubFor(any(anyUrl()).atPriority(10).willReturn(ok()));
        cardVault.stubFor(get(urlPathMatching("/api/cards/.*/active")).willReturn(okJson("true")));
        cardVault.stubFor(get(urlPathMatching("/api/cards/.*/limit"))
                .willReturn(okJson("{\"totalLimit\":100000.0,\"availableLimit\":100000.0}")));
    }

    @Test
    void swipesShowUpInTheBillWhichCanThenBePaid() throws Exception {
        String month = YearMonth.now().toString();

        swipe(650).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCESS"));
        swipe(350).andExpect(status().isOk());

        mvc.perform(post("/api/bills/generate/" + CARD + "/" + month))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDue").value(1000.0))
                .andExpect(jsonPath("$.minimumDue").value(50.0));
        mvc.perform(post("/api/bills/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"" + CARD + "\",\"billingCycle\":\"" + month + "\",\"amountPaid\":1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billStatus").value("PAID"));
    }

    @Test
    void purchaseIsNotRecordedAsSuccessfulWhenTheLimitCouldNotBeTaken() throws Exception {
        cardVault.stubFor(put(urlPathMatching(DEDUCT)).willReturn(aResponse().withStatus(500)));

        swipe(650).andExpect(status().isBadRequest());

        assertThat(transactions.findByCardNumber(CARD)).isEmpty();
        assertThat(rewards.findByCardNumber(CARD)).isEmpty();
    }

    @Test
    void purchaseIsDeclinedWhenAnotherOneUsedUpTheLimitFirst() throws Exception {
        cardVault.stubFor(put(urlPathMatching(DEDUCT)).willReturn(aResponse().withStatus(400)));

        swipe(650).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.declineReason").value("INSUFFICIENT_LIMIT"));

        assertThat(transactions.findByCardNumber(CARD)).extracting(Transaction::getStatus)
                .containsExactly(TransactionStatus.DECLINED);
        assertThat(rewards.findByCardNumber(CARD)).isEmpty();
    }

    private ResultActions swipe(double amount) throws Exception {
        return mvc.perform(post("/api/transactions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cardNumber\":\"" + CARD + "\",\"merchantName\":\"Zomato\",\"amount\":" + amount + "}"));
    }
}

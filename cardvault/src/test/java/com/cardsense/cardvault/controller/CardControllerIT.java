package com.cardsense.cardvault.controller;

import com.cardsense.cardvault.dto.request.CardIssueRequest;
import com.cardsense.cardvault.dto.response.CardResponse;
import com.cardsense.cardvault.dto.response.LimitResponse;
import com.cardsense.cardvault.enums.CardStatus;
import com.cardsense.cardvault.enums.CardType;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.service.CardService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CardController.class)
class CardControllerIT {

    private static final String CARD = "4111111111111111";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CardService cardService;

    @Test
    void cardIsIssued() throws Exception {
        when(cardService.issueCard(new CardIssueRequest(1L, CardType.ELITE))).thenReturn(card(CardStatus.ACTIVE));

        mvc.perform(post("/api/cards/issue").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"cardType\":\"ELITE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNumber").value(CARD))
                .andExpect(jsonPath("$.cardStatus").value("ACTIVE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"cardType\":\"ELITE\"}",
            "{\"customerId\":1}",
            "{\"customerId\":1,\"cardType\":\"GOLD\"}"
    })
    void incompleteOrUnknownCardTypeIsRejected(String body) throws Exception {
        mvc.perform(post("/api/cards/issue").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(cardService);
    }

    @Test
    void cardsCanBeLookedUp() throws Exception {
        when(cardService.getCard(CARD)).thenReturn(card(CardStatus.ACTIVE));
        when(cardService.getCardsByCustomer(1L)).thenReturn(List.of(card(CardStatus.ACTIVE)));

        mvc.perform(get("/api/cards/" + CARD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNumber").value(CARD));
        mvc.perform(get("/api/cards/customer/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void cardCanBeBlockedAndUnblocked() throws Exception {
        when(cardService.blockCard(CARD)).thenReturn(card(CardStatus.BLOCKED));
        when(cardService.unblockCard(CARD)).thenReturn(card(CardStatus.ACTIVE));

        mvc.perform(put("/api/cards/" + CARD + "/block")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cardStatus").value("BLOCKED"));
        mvc.perform(put("/api/cards/" + CARD + "/unblock")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cardStatus").value("ACTIVE"));
    }

    @Test
    void limitAndActiveStatusAreReturned() throws Exception {
        when(cardService.getLimitDetails(CARD)).thenReturn(LimitResponse.builder().cardNumber(CARD)
                .totalLimit(100000.0).usedLimit(25000.0).availableLimit(75000.0).utilizationPercentage(25.0).build());
        when(cardService.isCardActive(CARD)).thenReturn(true);

        mvc.perform(get("/api/cards/" + CARD + "/limit")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLimit").value(100000.0))
                .andExpect(jsonPath("$.availableLimit").value(75000.0));
        mvc.perform(get("/api/cards/" + CARD + "/active")).andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void limitAndPointsCanBeChanged() throws Exception {
        mvc.perform(put("/api/cards/" + CARD + "/limit/deduct?amount=650.5")).andExpect(status().isOk());
        mvc.perform(put("/api/cards/" + CARD + "/limit/restore?amount=500")).andExpect(status().isOk());
        mvc.perform(put("/api/cards/" + CARD + "/rewards/add?points=12")).andExpect(status().isOk());

        verify(cardService).updateUsedLimit(CARD, 650.5);
        verify(cardService).restoreLimit(CARD, 500.0);
        verify(cardService).addRewardPoints(CARD, 12);
    }

    @Test
    void missingAmountIsRejected() throws Exception {
        mvc.perform(put("/api/cards/" + CARD + "/limit/deduct")).andExpect(status().isBadRequest());

        verifyNoInteractions(cardService);
    }

    @Test
    void notEnoughLimitGives400() throws Exception {
        doThrow(new CardOperationException("Insufficient credit limit")).when(cardService).updateUsedLimit(CARD, 999.0);

        mvc.perform(put("/api/cards/" + CARD + "/limit/deduct?amount=999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Insufficient credit limit"));
    }

    private CardResponse card(CardStatus status) {
        return CardResponse.builder().id(1L).cardNumber(CARD).cardType(CardType.ELITE).cardStatus(status).build();
    }
}

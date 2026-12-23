package com.cardsense.spendwise.client;

import com.cardsense.spendwise.SpendWiseApplication;
import com.cardsense.spendwise.exception.TransactionException;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.stream.Stream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Real HTTP calls to a pretend CardVault (WireMock)
@Timeout(10)
class CardVaultClientIT {

    private static final String CARD = "4111111111111111";

    @RegisterExtension
    static WireMockExtension cardVault = WireMockExtension.newInstance().build();

    private CardVaultClient client;

    @BeforeEach
    void createClient() {
        client = new CardVaultClient(new SpendWiseApplication()
                .restTemplate(Duration.ofMillis(500), Duration.ofMillis(500)));
        ReflectionTestUtils.setField(client, "cardVaultBaseUrl", cardVault.baseUrl());
    }

    // Four ways CardVault can let us down
    static Stream<ResponseDefinitionBuilder> cardVaultIsBroken() {
        return Stream.of(
                aResponse().withStatus(500),
                aResponse().withStatus(503),
                aResponse().withFixedDelay(3000),
                aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
    }

    // ---------- When everything works ----------

    @Test
    void activeStatusIsRead() {
        cardVault.stubFor(get("/api/cards/" + CARD + "/active").willReturn(okJson("true")));
        cardVault.stubFor(get("/api/cards/blocked/active").willReturn(okJson("false")));

        assertThat(client.isCardActive(CARD)).isTrue();
        assertThat(client.isCardActive("blocked")).isFalse();
    }

    @Test
    void limitDetailsAreRead() {
        cardVault.stubFor(get("/api/cards/" + CARD + "/limit")
                .willReturn(okJson("{\"totalLimit\":100000.0,\"availableLimit\":75000.0}")));

        assertThat(client.getCardLimitDetails(CARD).get("availableLimit")).isEqualTo(75000.0);
    }

    @Test
    void changesAreSentToTheRightAddress() {
        cardVault.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)));

        assertThat(client.updateUsedLimit(CARD, 650.5)).isTrue();
        client.restoreLimit(CARD, 500.0);
        client.addRewardPoints(CARD, 12);

        cardVault.verify(putRequestedFor(urlPathEqualTo("/api/cards/" + CARD + "/limit/deduct"))
                .withQueryParam("amount", equalTo("650.5")));
        cardVault.verify(putRequestedFor(urlPathEqualTo("/api/cards/" + CARD + "/limit/restore"))
                .withQueryParam("amount", equalTo("500.0")));
        cardVault.verify(putRequestedFor(urlEqualTo("/api/cards/" + CARD + "/rewards/add?points=12")));
    }

    @Test
    void refusedDeductionIsReportedAsFalse() {
        cardVault.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(400)));

        assertThat(client.updateUsedLimit(CARD, 999999.0)).isFalse();
    }

    // ---------- When CardVault is broken ----------

    @ParameterizedTest
    @MethodSource("cardVaultIsBroken")
    void cardCountsAsInactiveSoNothingIsApproved(ResponseDefinitionBuilder failure) {
        cardVault.stubFor(any(anyUrl()).willReturn(failure));

        assertThat(client.isCardActive(CARD)).isFalse();
    }

    @ParameterizedTest
    @MethodSource("cardVaultIsBroken")
    void moneyOperationsStopWithAnError(ResponseDefinitionBuilder failure) {
        cardVault.stubFor(any(anyUrl()).willReturn(failure));

        assertThatThrownBy(() -> client.getCardLimitDetails(CARD)).isInstanceOf(TransactionException.class);
        assertThatThrownBy(() -> client.updateUsedLimit(CARD, 650.0)).isInstanceOf(TransactionException.class);
        assertThatThrownBy(() -> client.restoreLimit(CARD, 650.0)).isInstanceOf(TransactionException.class);
    }

    @ParameterizedTest
    @MethodSource("cardVaultIsBroken")
    void missedRewardPointsDoNotStopAPurchase(ResponseDefinitionBuilder failure) {
        cardVault.stubFor(any(anyUrl()).willReturn(failure));

        assertThatCode(() -> client.addRewardPoints(CARD, 12)).doesNotThrowAnyException();
    }
}

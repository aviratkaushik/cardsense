package com.cardsense.spendwise.client;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslJsonRootValue;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;
import au.com.dius.pact.core.model.annotations.PactDirectory;
import com.cardsense.spendwise.SpendWiseApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Writes ../contracts/SpendWise-CardVault.json: everything SpendWise relies on in CardVault.
// CardVault's own build then checks itself against that file.
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "CardVault", pactVersion = PactSpecVersion.V3)
@PactDirectory("../contracts")
class CardVaultContractIT {

    private static final String CARD_EXISTS = "card 4111111111111111 is active with 100000 available";
    private static final String CARD = "/api/cards/4111111111111111";

    @Pact(consumer = "SpendWise")
    RequestResponsePact activeStatus(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("a question whether the card is active")
                .path(CARD + "/active").method("GET")
                .willRespondWith().status(200).body(PactDslJsonRootValue.booleanType(true))
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "activeStatus")
    void activeStatusCanBeRead(MockServer cardVault) {
        assertThat(clientFor(cardVault).isCardActive("4111111111111111")).isTrue();
    }

    @Pact(consumer = "SpendWise")
    RequestResponsePact limitDetails(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("a request for the limit details")
                .path(CARD + "/limit").method("GET")
                .willRespondWith().status(200).body(new PactDslJsonBody()
                        .numberType("totalLimit", 100000.0)
                        .numberType("availableLimit", 100000.0))
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "limitDetails")
    void limitDetailsCanBeRead(MockServer cardVault) {
        Map<?, ?> limit = clientFor(cardVault).getCardLimitDetails("4111111111111111");

        assertThat(limit.get("totalLimit")).isNotNull();
        assertThat(limit.get("availableLimit")).isNotNull();
    }

    @Pact(consumer = "SpendWise")
    RequestResponsePact deductLimit(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("a purchase within the limit")
                .path(CARD + "/limit/deduct").method("PUT").query("amount=650.0")
                .willRespondWith().status(200)
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "deductLimit")
    void purchaseWithinTheLimitIsAccepted(MockServer cardVault) {
        assertThat(clientFor(cardVault).updateUsedLimit("4111111111111111", 650.0)).isTrue();
    }

    @Pact(consumer = "SpendWise")
    RequestResponsePact deductTooMuch(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("a purchase above the limit")
                .path(CARD + "/limit/deduct").method("PUT").query("amount=100001.0")
                .willRespondWith().status(400)
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "deductTooMuch")
    void purchaseAboveTheLimitIsRefusedWith400(MockServer cardVault) {
        assertThat(clientFor(cardVault).updateUsedLimit("4111111111111111", 100001.0)).isFalse();
    }

    @Pact(consumer = "SpendWise")
    RequestResponsePact restoreLimit(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("a bill payment")
                .path(CARD + "/limit/restore").method("PUT").query("amount=500.0")
                .willRespondWith().status(200)
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "restoreLimit")
    void limitCanBeGivenBack(MockServer cardVault) {
        clientFor(cardVault).restoreLimit("4111111111111111", 500.0);
    }

    @Pact(consumer = "SpendWise")
    RequestResponsePact addPoints(PactDslWithProvider cardVault) {
        return cardVault.given(CARD_EXISTS)
                .uponReceiving("earned reward points")
                .path(CARD + "/rewards/add").method("PUT").query("points=12")
                .willRespondWith().status(200)
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "addPoints")
    void rewardPointsCanBeAdded(MockServer cardVault) {
        clientFor(cardVault).addRewardPoints("4111111111111111", 12);
    }

    private CardVaultClient clientFor(MockServer cardVault) {
        CardVaultClient client = new CardVaultClient(
                new SpendWiseApplication().restTemplate(Duration.ofSeconds(5), Duration.ofSeconds(5)));
        ReflectionTestUtils.setField(client, "cardVaultBaseUrl", cardVault.getUrl());
        return client;
    }
}

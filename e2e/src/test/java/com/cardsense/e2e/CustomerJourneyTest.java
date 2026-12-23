package com.cardsense.e2e;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

// Uses CardSense the way a customer would. Both services must already be running.
class CustomerJourneyTest {

    private static final String CARD_VAULT = System.getenv().getOrDefault("CARDVAULT_URL", "http://localhost:8080");
    private static final String SPEND_WISE = System.getenv().getOrDefault("SPENDWISE_URL", "http://localhost:8081");

    private String card;

    @BeforeAll
    static void waitForBothServices() throws InterruptedException {
        waitFor(CARD_VAULT + "/api/customers/0");
        waitFor(SPEND_WISE + "/api/rewards/none");
    }

    // Every test gets its own new customer, so the tests can run in any order and more than once
    @BeforeEach
    void rajeshGetsACardWithALimitOf270000() {
        long unique = ThreadLocalRandom.current().nextLong(100_000_000_000L, 999_999_999_999L);
        String letters = "" + letter(unique) + letter(unique / 26) + letter(unique / 676) + letter(unique / 17576) + "K";
        int customerId = given().contentType(ContentType.JSON).body(Map.of(
                        "fullName", "Rajesh Kumar",
                        "panNumber", letters + (1000 + unique % 9000) + letter(unique / 456976),
                        "aadhaarNumber", String.valueOf(unique),
                        "monthlyIncome", 45000,
                        "creditScore", 760,
                        "phone", "9876543210"))
                .post(CARD_VAULT + "/api/customers")
                .then().statusCode(200).body("creditScoreBand", equalTo("EXCELLENT"))
                .extract().path("id");
        card = given().contentType(ContentType.JSON).body(Map.of("customerId", customerId, "cardType", "ELITE"))
                .post(CARD_VAULT + "/api/cards/issue")
                .then().statusCode(200).body("creditLimit", equalTo(270000f))
                .extract().path("cardNumber");
    }

    @Test
    void spendGetABillPayItAndGetTheLimitBack() {
        swipe("Zomato", 650).body("status", equalTo("SUCCESS")).body("category", equalTo("FOOD"));
        String month = swipe("IRCTC", 8500).body("category", equalTo("TRAVEL")).extract().path("billingCycle");
        swipe("Amazon", 3200).body("category", equalTo("SHOPPING"));
        swipe("Indian Oil", 2000).body("category", equalTo("FUEL"));
        assertLimitUsed(14350);

        given().get(SPEND_WISE + "/api/analytics/" + card + "/" + month).then().statusCode(200)
                .body("totalSpend", equalTo(14350f))
                .body("topCategory", equalTo("TRAVEL"))
                .body("totalTransactions", equalTo(4))
                .body("velocityStatus", equalTo("SAFE"));
        given().get(SPEND_WISE + "/api/rewards/" + card).then().statusCode(200)
                .body("availablePoints", equalTo(12 + 170 + 64 + 40));

        given().post(SPEND_WISE + "/api/bills/generate/" + card + "/" + month).then().statusCode(200)
                .body("totalDue", equalTo(14350f))
                .body("minimumDue", equalTo(717.5f));
        pay(month, 5000).statusCode(200).body("billStatus", equalTo("PARTIALLY_PAID"));
        assertLimitUsed(9350);
        pay(month, 9350).statusCode(200).body("billStatus", equalTo("PAID"));
        assertLimitUsed(0);
    }

    @Test
    void blockedCardIsDeclinedUntilItIsUnblocked() {
        given().put(CARD_VAULT + "/api/cards/" + card + "/block").then().statusCode(200);
        swipe("Zomato", 650).body("status", equalTo("DECLINED"))
                .body("declineReason", equalTo("CARD_BLOCKED_OR_NOT_FOUND"));

        given().put(CARD_VAULT + "/api/cards/" + card + "/unblock").then().statusCode(200);
        swipe("Zomato", 650).body("status", equalTo("SUCCESS"));
        assertLimitUsed(650);
    }

    @Test
    void purchaseAboveTheLimitIsDeclined() {
        swipe("Apple Store", 270001).body("status", equalTo("DECLINED"))
                .body("declineReason", equalTo("INSUFFICIENT_LIMIT"));

        assertLimitUsed(0);
    }

    @Test
    void payingMoreThanTheBillIsRefused() {
        String month = swipe("Amazon", 9350).extract().path("billingCycle");
        given().post(SPEND_WISE + "/api/bills/generate/" + card + "/" + month).then().statusCode(200);

        pay(month, 9400).statusCode(400).body("error", containsString("exceeds remaining due"));

        assertLimitUsed(9350);
    }

    @Test
    void twentySwipesAtOnceCannotOverspendTheCard() throws Exception {
        int swipes = 20;
        ExecutorService threads = Executors.newFixedThreadPool(swipes);
        CyclicBarrier startLine = new CyclicBarrier(swipes);
        List<Future<Response>> responses = new ArrayList<>();
        for (int i = 0; i < swipes; i++) {
            responses.add(threads.submit(() -> {
                startLine.await();
                return postSwipe("Amazon", 54000);   // the limit has room for exactly 5
            }));
        }

        int approved = 0;
        for (Future<Response> future : responses) {
            Response response = future.get();
            assertThat(response.statusCode()).as(response.asString()).isEqualTo(200);
            if ("SUCCESS".equals(response.path("status"))) approved++;
        }
        threads.shutdown();

        assertThat(approved).isEqualTo(5);
        assertLimitUsed(270000);
        given().get(SPEND_WISE + "/api/rewards/" + card).then().statusCode(200)
                .body("availablePoints", equalTo(5 * 1080));
    }

    // ---------- Helpers ----------

    private Response postSwipe(String merchant, double amount) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("cardNumber", card, "merchantName", merchant, "amount", amount))
                .post(SPEND_WISE + "/api/transactions");
    }

    private ValidatableResponse swipe(String merchant, double amount) {
        return postSwipe(merchant, amount).then().statusCode(200);
    }

    private ValidatableResponse pay(String month, double amount) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("cardNumber", card, "billingCycle", month, "amountPaid", amount))
                .post(SPEND_WISE + "/api/bills/pay").then();
    }

    private void assertLimitUsed(double expected) {
        given().get(CARD_VAULT + "/api/cards/" + card + "/limit").then().statusCode(200)
                .body("usedLimit", equalTo((float) expected))
                .body("availableLimit", equalTo((float) (270000 - expected)));
    }

    private static char letter(long number) {
        return (char) ('A' + number % 26);
    }

    // A 404 is fine here: it means the service is up and answering
    private static void waitFor(String url) throws InterruptedException {
        for (int attempt = 0; attempt < 90; attempt++) {
            try {
                if (given().get(url).statusCode() == 404) return;
            } catch (Exception notUpYet) {
                // try again
            }
            Thread.sleep(1000);
        }
        throw new IllegalStateException("Not reachable: " + url + ". Start both services first (see the README).");
    }
}

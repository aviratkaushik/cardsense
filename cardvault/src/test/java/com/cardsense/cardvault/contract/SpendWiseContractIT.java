package com.cardsense.cardvault.contract;

import au.com.dius.pact.provider.junit5.HttpTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import au.com.dius.pact.provider.spring.spring7.PactVerificationSpring7Provider;
import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.enums.CardStatus;
import com.cardsense.cardvault.repository.CreditCardRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

// Replays every request in ../contracts against the real CardVault.
// Fails if CardVault changes something SpendWise depends on.
@Provider("CardVault")
@PactFolder("../contracts")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SpendWiseContractIT {

    @LocalServerPort
    private int port;

    @Autowired
    private CreditCardRepository cards;

    @BeforeEach
    void callTheRealCardVault(PactVerificationContext context) {
        context.setTarget(new HttpTestTarget("localhost", port));
    }

    @AfterEach
    void removeCard() {
        cards.deleteAll();
    }

    @State("card 4111111111111111 is active with 100000 available")
    void cardExists() {
        cards.save(CreditCard.builder().cardNumber("4111111111111111").cardStatus(CardStatus.ACTIVE)
                .creditLimit(100000.0).usedLimit(0.0).availableLimit(100000.0).rewardPoints(0).build());
    }

    @TestTemplate
    @ExtendWith(PactVerificationSpring7Provider.class)
    void cardVaultKeepsItsPromise(PactVerificationContext context) {
        context.verifyInteraction();
    }
}

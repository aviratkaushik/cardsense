package com.cardsense.cardvault.service;

import com.cardsense.cardvault.entity.CreditCard;
import com.cardsense.cardvault.enums.CardStatus;
import com.cardsense.cardvault.exception.CardOperationException;
import com.cardsense.cardvault.repository.CreditCardRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

// Many purchases on one card at the same instant, against the real database
@SpringBootTest
@Timeout(60)
class SimultaneousSpendingIT {

    private static final String CARD = "4999999999999999";
    private static final int PURCHASES = 20;

    @Autowired
    private CardService cardService;

    @Autowired
    private CreditCardRepository cards;

    @BeforeEach
    void createCardWithRoomForFivePurchases() {
        cards.save(CreditCard.builder().cardNumber(CARD).cardStatus(CardStatus.ACTIVE)
                .creditLimit(50000.0).usedLimit(0.0).availableLimit(50000.0).rewardPoints(0).build());
    }

    @AfterEach
    void removeCard() {
        cards.deleteAll();
    }

    @Test
    void onlyAsManyPurchasesSucceedAsTheLimitAllows() throws Exception {
        long approved = atTheSameTime(() -> cardService.updateUsedLimit(CARD, 10000.0));

        assertThat(approved).isEqualTo(5);
        CreditCard card = cards.findByCardNumber(CARD).orElseThrow();
        assertThat(card.getUsedLimit()).isEqualTo(50000.0);
        assertThat(card.getAvailableLimit()).isZero();
    }

    @Test
    void noRewardPointsAreLost() throws Exception {
        atTheSameTime(() -> cardService.addRewardPoints(CARD, 10));

        assertThat(cards.findByCardNumber(CARD).orElseThrow().getRewardPoints()).isEqualTo(PURCHASES * 10);
    }

    // Starts every thread together and returns how many calls were accepted
    private long atTheSameTime(Runnable purchase) throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(PURCHASES);
        CyclicBarrier startLine = new CyclicBarrier(PURCHASES);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < PURCHASES; i++) {
                results.add(threads.submit(() -> {
                    startLine.await();
                    try {
                        purchase.run();
                        return true;
                    } catch (CardOperationException refused) {
                        return false;
                    }
                }));
            }
            long approved = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) approved++;
            }
            return approved;
        } finally {
            threads.shutdownNow();
        }
    }
}

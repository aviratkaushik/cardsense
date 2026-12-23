package com.cardsense.cardvault;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Passes only if Spring can read the settings, create every class and connect to the database
@SpringBootTest
class CardVaultStartsIT {

    @Test
    void applicationStarts() {
    }
}

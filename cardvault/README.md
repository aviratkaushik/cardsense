# CardVault

Credit card and customer management service for [CardSense](../README.md). Runs on port 8080.

It owns customer KYC data and card state, and is the single source of truth for credit limits. SpendWise never stores limits itself; it reads and updates them through CardVault's internal endpoints.

## Business rules

- PAN and Aadhaar must be unique.
- Credit score bands: 750+ EXCELLENT, 650–749 GOOD, 550–649 AVERAGE, below 550 POOR.
- Credit limit = monthly income × 6 / 4 / 2 / 1 by band. The multipliers live in `application.properties` (`card.limit.multiplier.*`).
- New cards are ACTIVE with a 16-digit number starting with 4 and a 5-year expiry.
- A blocked card can't be blocked again; only a blocked card can be unblocked.
- Deducting more than the available limit is rejected. Restoring limit never pushes used limit below zero.

## Structure

```
controller/   CustomerController, CardController
service/      CustomerService, CardService
repository/   CustomerRepository, CreditCardRepository
entity/       Customer, CreditCard
dto/          request + response objects
enums/        CardType, CardStatus, CreditScoreBand
exception/    GlobalExceptionHandler and custom exceptions
```

## Run and test

```bash
./mvnw spring-boot:run
./mvnw clean verify
```

The full endpoint list is in the [main README](../README.md#api-overview).

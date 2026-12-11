# SpendWise

Transaction processing and spend intelligence service for [CardSense](../README.md). Runs on port 8081 and needs CardVault running on 8080.

## What it does

- **Transactions:** the client sends only card number, merchant and amount. SpendWise checks with CardVault that the card is active and has enough limit, then fills in category, billing cycle and reward points.
- **Categorisation:** merchant names are matched against keywords for 9 categories (food, travel, shopping, fuel, healthcare, entertainment, utilities, education, other). Keywords must appear as whole words, so "Ola Cabs" is travel but "Motorola" is not.
- **Analytics:** spend by category, top category, utilisation and a velocity status (SAFE < 50%, MODERATE < 80%, WARNING < 95%, CRITICAL).
- **Forecast:** month-end spend = spend so far ÷ days elapsed × days in month.
- **Bills:** minimum due is 5% of the total and the due date is 20 days after generation. Payments above the remaining due are rejected. Each payment restores that much limit in CardVault, and the payment is not recorded if CardVault can't be reached.
- **Rewards:** 2 points per ₹100, 12-month expiry, 1 point = ₹0.25, warnings within 60 and 30 days of expiry.

Thresholds are configurable in `application.properties` (`spend.*`), and the CardVault URL is set by `cardvault.base.url`.

## Failure handling

| CardVault call | If CardVault is down |
|---|---|
| Is card active | Transaction declined |
| Limit check / deduct | Error returned, transaction not completed |
| Add reward points | Logged; the transaction still succeeds |
| Restore limit on payment | Payment rejected and not recorded |

## Structure

```
controller/   TransactionController, AnalyticsController, BillController, RewardController
service/      TransactionService, SpendSummaryService, BillService, RewardService, HelperService
client/       CardVaultClient (all RestTemplate calls to CardVault)
repository/   Transaction, BillStatement, RewardAccount, SpendSummary repositories
entity/       Transaction, BillStatement, RewardAccount, SpendSummary
enums/        SpendCategory, TransactionStatus, VelocityStatus, BillStatus
```

## Run and test

```bash
./mvnw spring-boot:run
./mvnw test
```

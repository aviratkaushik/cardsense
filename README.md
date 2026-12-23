# CardSense

[![CI](https://github.com/aviratkaushik/cardsense/actions/workflows/ci.yml/badge.svg)](https://github.com/aviratkaushik/cardsense/actions/workflows/ci.yml)

Two Spring Boot microservices for credit card management and spend intelligence.

- **CardVault** (port 8080) owns customers and cards: KYC onboarding, card issuance, credit limits, block/unblock and reward balances.
- **SpendWise** (port 8081) owns transactions and insights: auto-categorisation, spend velocity, month-end forecasts, billing and reward expiry alerts.

Each service has its own database. They share nothing except a REST contract: SpendWise calls CardVault to verify cards and keep limits in sync.

## Architecture

```mermaid
flowchart LR
    Client[Postman / frontend]
    subgraph CV[CardVault :8080]
        CVAPI[REST API] --> CVS[Services] --> CVDB[(H2: customers, credit_cards)]
    end
    subgraph SW[SpendWise :8081]
        SWAPI[REST API] --> SWS[Services] --> SWDB[(H2: transactions, bills,<br/>rewards, spend summaries)]
        SWS --> CLIENT[CardVaultClient]
    end
    Client --> CVAPI
    Client --> SWAPI
    CLIENT -- "is active? / limit? / deduct /<br/>restore / add points" --> CVAPI
```

Both services follow the same layered structure: Controller → Service → Repository, with request/response DTOs, Bean Validation and a global exception handler.

## How a card swipe is processed

```mermaid
sequenceDiagram
    participant C as Client
    participant S as SpendWise
    participant V as CardVault
    C->>S: POST /api/transactions {card, merchant, amount}
    S->>V: GET /cards/{n}/active
    alt card blocked or unknown
        S-->>C: DECLINED (CARD_BLOCKED_OR_NOT_FOUND)
    end
    S->>V: GET /cards/{n}/limit
    alt amount > available limit
        S-->>C: DECLINED (INSUFFICIENT_LIMIT)
    end
    S->>S: auto-tag category, compute reward points
    S->>V: PUT /cards/{n}/limit/deduct
    alt CardVault refuses (limit just used up)
        S-->>C: DECLINED (INSUFFICIENT_LIMIT)
    end
    S->>S: save transaction (give the limit back if this fails)
    S->>V: PUT /cards/{n}/rewards/add
    S->>S: update spend summary (velocity, top category)
    S-->>C: SUCCESS
```

Paying a bill works the other way round: SpendWise rejects any payment above the remaining due, asks CardVault to restore that much credit limit, and only then records the payment. If CardVault is unreachable, the payment is not recorded, so the two services never disagree.

Every change to a card's limit, a bill or a points balance locks that row first, so simultaneous requests can't overspend a card or pay a bill twice.

## Features

| CardVault | SpendWise |
|---|---|
| Customer onboarding with PAN/Aadhaar duplicate checks | Transactions from just card number, merchant and amount |
| Credit score banding (EXCELLENT / GOOD / AVERAGE / POOR) | Merchant auto-tagging into 9 spend categories |
| Credit limit = income × 6 / 4 / 2 / 1 by band (configurable) | Spend velocity: SAFE / MODERATE / WARNING / CRITICAL |
| 5 card types, auto-generated card number, 5-year expiry | Month-end spend forecast from the current daily rate |
| Block / unblock with state checks | Monthly bills with 5% minimum due and 20-day due date |
| Live used / available limit and utilisation | Partial and full payments, overpayment rejected |
| Internal APIs consumed by SpendWise | Reward points with 30- and 60-day expiry warnings |

## API overview

**CardVault (8080)**

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/customers` | Register a customer |
| GET | `/api/customers/{id}` | Get a customer |
| POST | `/api/cards/issue` | Issue a card |
| GET | `/api/cards/{cardNumber}` | Card details |
| GET | `/api/cards/customer/{customerId}` | Cards for a customer |
| PUT | `/api/cards/{cardNumber}/block` | Block a card |
| PUT | `/api/cards/{cardNumber}/unblock` | Unblock a card |
| GET | `/api/cards/{cardNumber}/limit` | Limit and utilisation |
| GET | `/api/cards/{cardNumber}/active` | Internal: is the card active |
| PUT | `/api/cards/{cardNumber}/limit/deduct?amount=` | Internal: use limit |
| PUT | `/api/cards/{cardNumber}/limit/restore?amount=` | Internal: give limit back |
| PUT | `/api/cards/{cardNumber}/rewards/add?points=` | Internal: add points |

**SpendWise (8081)**

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/transactions` | Post a transaction |
| GET | `/api/transactions/card/{cardNumber}` | Full history |
| GET | `/api/transactions/card/{cardNumber}/cycle/{cycle}` | History for a billing cycle |
| GET | `/api/analytics/{cardNumber}/{cycle}` | Spend analytics and forecast |
| POST | `/api/bills/generate/{cardNumber}/{cycle}` | Generate a bill |
| POST | `/api/bills/pay` | Pay a bill |
| GET | `/api/bills/{cardNumber}/{cycle}` | Get a bill |
| GET | `/api/bills/{cardNumber}/all` | All bills for a card |
| GET | `/api/rewards/{cardNumber}` | Points, expiry and value |

A billing cycle is written as `yyyy-MM`, for example `2026-07`.

## Running locally

Requires Java 17 or newer. Start CardVault first, since SpendWise depends on it.

```bash
cd cardvault && ./mvnw spring-boot:run     # terminal 1, port 8080
cd spendwise && ./mvnw spring-boot:run     # terminal 2, port 8081
```

Or start both with Docker: `docker compose up --build`

H2 consoles are at `http://localhost:8080/h2-console` (`jdbc:h2:mem:cardVaultDB`) and `http://localhost:8081/h2-console` (`jdbc:h2:mem:spendWiseDB`), user `sa`, no password. Both databases are in-memory and reset on restart.

### Quick demo

```bash
curl -X POST localhost:8080/api/customers -H 'Content-Type: application/json' -d '{
  "fullName":"Rajesh Kumar","panNumber":"ABCPK1234R","aadhaarNumber":"123456789012",
  "monthlyIncome":45000,"creditScore":760,"phone":"9876543210","email":"rajesh@email.com"}'

curl -X POST localhost:8080/api/cards/issue -H 'Content-Type: application/json' \
  -d '{"customerId":1,"cardType":"ELITE"}'          # note the cardNumber

curl -X POST localhost:8081/api/transactions -H 'Content-Type: application/json' \
  -d '{"cardNumber":"<cardNumber>","merchantName":"Zomato","amount":650}'
```

## Tests

| Kind | Where | What it checks | Tests |
|---|---|---|---|
| Unit | `*Test` in each service | Business rules of every service class, with mocks and a fixed clock | 156 |
| Integration | `*IT` in each service | HTTP layer, real database queries, CardVault failures and timeouts (WireMock), simultaneous requests | 72 |
| Contract | `contract/` and `CardVaultContractIT` | SpendWise and CardVault agree on their API (Pact, file in `contracts/`) | 12 |
| End-to-end | `e2e/` | Five customer journeys with both services running | 5 |

Line coverage is above 98% in both services, and the build fails below 80%.

```bash
# Inside cardvault/ or spendwise/
./mvnw test                                       # unit tests only
./mvnw clean verify                               # unit + integration + contract tests, coverage report and minimum
./mvnw test-compile pitest:mutationCoverage       # mutation tests: plants small bugs, checks a test notices

# From the main folder, with both services running (docker compose up --build)
cd e2e && ./mvnw test                             # end-to-end journeys
k6 run load/swipes.js                             # load test: 50 customers for one minute
```

Reports: `target/site/jacoco/index.html` (coverage) and `target/pit-reports/index.html` (mutations).

GitHub Actions runs everything except the load test on every push and pull request.

## Tech stack

Java 17+, Spring Boot 4.1, Spring Web MVC, Spring Data JPA / Hibernate, H2, RestTemplate, Jakarta Bean Validation, Lombok, JUnit, Mockito, AssertJ, WireMock, Pact, REST Assured, JaCoCo, PIT, k6, Docker, GitHub Actions, Maven.

## Not yet built

Authentication (Spring Security + JWT), a persistent database (MySQL/PostgreSQL), Swagger/OpenAPI docs, a fraud-detection service and a React frontend.

Background: Built during my software engineering internship at TCS as a learning project and this is shared with permission.

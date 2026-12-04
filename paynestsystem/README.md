# PayNest: Merchant Order Desk and Unified Checkout

A commerce system built in plain Java 21 with Maven.

-Merchant order desk:customers, products, orders and a printed invoice.
-Unified checkout: one checkout path that accepts any payment rail (card, EFT, in-app wallet and buy-now-pay-later). The order total is the same for every rail; only the way the customer pays changes.
-Smart rails selection and transaction risk (Capstone 4): a policy-driven router that picks Provider A or Provider B for each payment attempt, labels its risk, and logs one explainable audit line per decision. See [Capstone 4](#capstone-4-smart-rails-selection-and-transaction-risk) below and the [design note](docs/capstone-4-design-note.md).

## Requirements

- Java 21
- Maven 3.9 or newer

## How to run

Clone the repository and go into the project folder:

```bash
git clone https://github.com/Umuzi-skillslab/merchant-order-desk-and-catalogue-engine-Tshifhiwa13.git
```
Run the demo (pays with CARD by default):

```bash
cd paynestsystem
mvn clean test  
mvn compile exec:java
```
Tests expected result:

```text
Tests run: 112, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```
### Choosing a payment rail for the demo:
Windows PowerShell:

```powershell
mvn compile exec:java "-Dexec.args=eft"
mvn compile exec:java "-Dexec.args=wallet"
mvn compile exec:java "-Dexec.args=bnpl"
mvn compile exec:java "-Dexec.args=wallet-low"
```

Git Bash, macOS or Linux:

```bash
mvn compile exec:java -Dexec.args="eft"
mvn compile exec:java -Dexec.args="wallet"
mvn compile exec:java -Dexec.args="bnpl"
mvn compile exec:java -Dexec.args="wallet-low"
```

| Option | What it shows |
|---|---|
| `card` (default) | Card payment, settles immediately |
| `eft` | Bank transfer, settles in 1-2 business days, with a bank reference |
| `wallet` | In-app wallet payment from a R50 000 balance |
| `bnpl` | Buy now, pay later in 4 instalments |
| `wallet-low` | Wallet with only R500: the payment is declined and the order stays open |

## Expected output (`mvn compile exec:java`)

```text
=======================================
************* PAYMENT INVOICE *********
=======================================
Order ID: 35
Customer: Tshifhiwa Makherana
Email: Fifi@example.org
Status: OPEN
=======================================
Product              Qty        Subtotal
=======================================
Hammer               1          150,00
Electric Drill       1          2000,00
Box of Nails         3          360,00
=======================================
Total Amount:                   2510,00
=======================================

=======================================
************* CHECKOUT ****************
=======================================
Order ID: 35
Amount due: R2510,00
Payment rail: CARD
---------------------------------------
Processing payment via CARD...
[CARD] Authorising card payment of R2510,00
Payment successful via CARD
Amount: R2510,00
Settles: immediate
---------------------------------------
Order #35 completed: R2510,00 paid via CARD. Status: PAID
=======================================
```

With `wallet-low`, the checkout ends with:

```text
[WALLET] Declined: balance R500,00 is lower than R2510,00
Payment failed via WALLET
---------------------------------------
Order #35 NOT completed: payment via WALLET failed. Status: OPEN
```

## Capstone 4: smart rails selection and transaction risk

For every payment attempt the system answers three questions: **which processor rail**, **what risk posture**, and **why**. The full design note, with a rule priority diagram, two replayable decision traces and the trade-offs, is in [`docs/capstone-4-design-note.md`](docs/capstone-4-design-note.md).

### Run the routing demo

```bash
cd paynestsystem
mvn clean test
mvn compile exec:java -Dexec.mainClass=com.paynestsystem.app.RoutingDemo
```

Windows PowerShell:

```powershell
mvn compile exec:java "-Dexec.mainClass=com.paynestsystem.app.RoutingDemo"
```

The demo wires the default policy and runs eight scenarios with fixed timestamps, so the output is the same on every run. The first three are the ones the brief requires:

| # | Scenario | Provider | fallbackUsed | Risk |
|---|---|---|---|---|
| 1 | Low amount: R200,00 to CAPITEC | PROVIDER_A | false | LOW |
| 2 | Unsupported bank: R300,00 to BANK_ZERO | none | false | LOW |
| 3 | Fallback: R200,00 to CAPITEC while Provider A is down | PROVIDER_B | true | LOW |
| 4 | Tie-break: R2500,00 to FNB (both qualify) | PROVIDER_A | false | LOW |
| 5 | High value: R60000,00 to INVESTEC | PROVIDER_B | false | HIGH |
| 6 | R20000,00 to TYMEBANK (only A reaches it, above A's band) | PROVIDER_A | true | MEDIUM |
| 7 | R150000,00 to FNB (above every limit) | none | true | HIGH |
| 8 | Five R150,00 attempts on ABSA, one minute apart | PROVIDER_A | false | LOW, LOW, MEDIUM, MEDIUM, HIGH |

`RoutingScenariosTest` asserts scenarios 1 to 3 (and runs the demo) as part of `mvn test`.

### Sample decision log line

There is one line per decision. The free-text reason comes last and is quoted:

```text
[ROUTE] ts=2026-12-03T08:00:00Z bank=CAPITEC amount=R200,00 risk=LOW provider=PROVIDER_A fallback=false rules=[bank.supported-by-any-provider:MATCH, PROVIDER_A.bank-support:MATCH, PROVIDER_A.amount-band:MATCH, PROVIDER_B.bank-support:MATCH, PROVIDER_B.amount-band:NO_MATCH] reason="Routed to PROVIDER_A: bank CAPITEC is supported by PROVIDER_A and amount R200,00 is within the PROVIDER_A band (up to R5000,00). Not qualified: PROVIDER_B: amount R200,00 is below the PROVIDER_B band (R1000,00 to R100000,00)."
```

### Business rules

- **Rule ordering:** lower `priority()` numbers run first. Priorities are unique, and each stage owns a band: GATE 1-99, PRIMARY 100-199, FALLBACK 200-299.
- **Conflict policy:** when several providers qualify, the first one in `RoutingConfig.getProviderPriority()` (`[PROVIDER_A, PROVIDER_B]`: A is cheaper) wins, and the reason says `Tie-break: ...`.
- **Unsupported bank:** if no provider reaches the bank, the decision has no provider, `fallbackUsed=false`, and a reason that names the bank. Fallback rules do not run.
- **Fallback:** the bank is supported but no provider qualified (out of band or down). `fallbackUsed=true`, and the reason says why. Fallback tries `[PROVIDER_B, PROVIDER_A]` (B has better uptime) and only uses a provider that reaches the bank, is within its hard limit and is up. If none can, no provider is chosen and the reason lists why.
- **Risk:** amount MEDIUM from R10000,00 and HIGH from R50000,00. Velocity counts attempts on the same bank in a 10-minute window, this one included: MEDIUM from 3 and HIGH from 5. The level is the higher of the two. Risk labels the attempt for review and does not block routing.
- **Money:** `Transaction` holds a `BigDecimal` rounded to cents. A `double` can only enter through `Transaction.fromBoundary(...)`.
- **No magic numbers:** every threshold, bank list, limit and order lives in `RoutingConfig` / `RiskConfig`, with a comment explaining each value.

### Packages added

| Package | Responsibility |
|---|---|
| `domain` | `Transaction`: amount (`BigDecimal`), bank and timestamp; immutable and validated. |
| `config` | `RoutingConfig` (banks, preferred bands, hard limits, tie-break and fallback order; validated as a whole), `AmountBand`, `RiskConfig`. |
| `rules` | `RoutingRule` (adds `id`, `stage`, `targetProvider`, `explain`), `AbstractRoutingRule`, `BankSupportRule` (gate and per-provider), `AmountRoutingRule`, `FallbackRule`, `RuleStage`, and `RuleBook`, which builds the rule set from config and assigns priorities. |
| `routing` | `DefaultRoutingEngine` (gate, then primary, then tie-break, then fallback; it holds no business numbers), `RouteDecision`, `DecisionLogger`. |
| `providers` | `BasePaymentProvider` simulation (availability toggle, bank check, upstream limit, references), `ProviderA`, `ProviderB`, and the typed `ProcessingResult` / `ProcessingOutcome`. |
| `risk` | `BasicRiskEvaluator` (amount tiers and velocity), `RiskAssessment` (level plus reasons), `TransactionHistory`, `InMemoryTransactionHistory`. |
| `service` | `PaymentRoutingService`: assess risk, route, record history, write one log line. `RoutedAttempt` holds the result. |
| `app` | `RoutingSetup` (the one place that wires concrete providers to the policy) and `RoutingDemo`. |

### Adding Provider C

1. Write a `ProviderC` class that extends `BasePaymentProvider` (an id and a reference prefix).
2. Add C's banks, preferred band, hard limit, and its place in `providerPriority` and `fallbackOrder` to `RoutingConfig`.
3. Add one provider to the list in `RoutingSetup`.

`RuleBook` then gives C priorities 120/121 and a fallback slot automatically. The engine, rule classes, `RouteDecision`, logger and risk code stay the same. `ProviderCExtensionTest` does exactly this with a provider that exists only in the test folder.

## Why a payment abstraction beats one big method

One `pay(order, type)` method full of `if card / else if EFT / else if wallet` puts every rail's rules in one place. That method must be edited, re-tested and re-reviewed every time the business adds a rail, and it repeats validation, logging and failure handling in every branch. With the `PaymentMethod` abstraction, checkout depends on one contract: charge this Rand amount, say whether it worked, and give a label. Each rail keeps its own behaviour in its own class. Shared rules, such as rejecting zero or negative amounts, are written once in the `AmountValidator` helper that every rail calls. Adding a rail becomes adding a class, not changing code that already handles real money, and each rail can be tested on its own.

## Design

```mermaid
classDiagram
    class PaymentMethod {
        <<interface>>
        +processPayment(double amount) boolean
        +getPaymentType() String
    }
    class AmountValidator {
        +isValid(double amount)$ boolean
        +validate(String paymentType, double amount)$ boolean
    }
    class Settlement {
        <<interface>>
        +describeSettlement() String
    }
    class InstantSettlement {
        <<interface>>
        +settlementTime() String
    }
    class BankSettlement {
        <<interface>>
        +settlementTime() String
        +getBankReference() String
    }
    Settlement <|-- InstantSettlement
    Settlement <|-- BankSettlement
    class Refundable {
        <<interface>>
        +refund(double amount) boolean
    }
    PaymentMethod <|.. CardPayment
    PaymentMethod <|.. EftPayment
    PaymentMethod <|.. WalletPayment
    PaymentMethod <|.. BuyNowPayLaterPayment
    InstantSettlement <|.. CardPayment
    Refundable <|.. CardPayment
    BankSettlement <|.. EftPayment
    InstantSettlement <|.. WalletPayment
    Refundable <|.. WalletPayment
    InstantSettlement <|.. BuyNowPayLaterPayment
    CheckoutService --> PaymentProcessor
    CheckoutService ..> PaymentMethod : uses
    CheckoutService ..> Order : totals and marks paid
    PaymentProcessor ..> PaymentMethod : uses
    PaymentProcessor ..> Settlement : describes
    CardPayment ..> AmountValidator : validates
```

| Package | Responsibility |
|---|---|
| `domain` | `Customer`, `Product`, `OrderItem`, `Order` and `OrderStatus`. Business rules only: no console output and no knowledge of payment rails. |
| `payment` | The `PaymentMethod` interface, the `AmountValidator` helper, the capability interfaces (`Settlement`, `InstantSettlement`, `BankSettlement`, `Refundable`), the four rails and `PaymentProcessor`. |
| `service` | `OrderService`, `OrderSummary` (prints the invoice) and `CheckoutService` (the single checkout path). |
| `util` | `RandFormat`: formats Rand amounts the same way everywhere, so the invoice and the checkout match. |
| `app` | `PayNestApplication`: builds the order and wires everything together. It is the only class that names concrete rails. |

### How checkout works

`CheckoutService.checkout(order, paymentMethod)`:

1. Rejects an empty order or an order that is already paid.
2. Calculates the total once with `order.calculateTotal()`.
3. If the total is R0,00 (only free items), completes the order straight away without asking any rail to charge it.
4. Otherwise passes exactly that amount to the chosen rail through `PaymentProcessor`.
5. Marks the order `PAID` only if the rail reports success. A declined payment leaves it `OPEN` so the customer can try another rail.

It accepts the `PaymentMethod` type and has no `if` or `switch` on the payment type.

### PaymentMethod interface plus capability interfaces

As the brief requires, `PaymentMethod` is an interface with two methods: `processPayment(double amount)` and `getPaymentType()`. Checkout depends only on this interface.

The shared amount rule (reject zero, negative and non-numeric amounts) is written once in the `AmountValidator` helper. Every rail starts its `processPayment` with `AmountValidator.validate(...)`, and refundable rails use `AmountValidator.isValid(...)` before refunding. The test `sharedValidationRejectsZeroNegativeAndNonNumericAmountsOnEveryRail` checks that every rail applies it.

Other interfaces group the rails by what they can do:

- `InstantSettlement`: the merchant is paid immediately (card, wallet, BNPL).
- `BankSettlement`: settles through the bank in 1-2 business days and has a bank reference (EFT).
- `Refundable`: money can be sent back (card, wallet). EFT is deliberately not refundable, because an EFT refund is a new bank transfer that operations would start, not a reversal.

`InstantSettlement` and `BankSettlement` both extend `Settlement`, and each describes its own settlement ("immediate", or "1-2 business days (reference: EFT-0001)"). `PaymentProcessor` asks only the one `Settlement` interface for that text, so settlement reporting never grows into a rail-by-rail check when a rail is added, and it never changes how a payment is processed.

## Adding a new rail: 

`BuyNowPayLaterPayment` was added to prove the design. It needed:

1. **One new file:** `payment/BuyNowPayLaterPayment.java`
2. **One line of wiring** in `PayNestApplication`: `rails.put("bnpl", BuyNowPayLaterPayment::new);`

`Order`, `CheckoutService` and `PaymentProcessor` did not change. The tests also include `RecordingPayment`, a rail that exists only in the test folder, which works with checkout without touching any production code.

## Business rules and assumptions

- **The amount charged equals the order total.** Checkout charges exactly the figure from `calculateTotal()`. A test confirms this, including for prices with cents.
- **Money is `BigDecimal` in the order.** The payment contract keeps the starter signature `processPayment(double amount)`. The total is rounded to cents and converted to `double` once, when it is handed to the rail. No calculations are done on the `double`.
- **Rounding.** Line subtotals are exact. The grand total is rounded once to 2 decimals (half-up). Example: 3 x R0,10 + 1 x R0,005 = R0,305, charged as R0,31.
- **Stable labels** for logs and receipts: `CARD`, `EFT`, `WALLET`, `BNPL`.
- **Success or failure** is the `true`/`false` returned by `processPayment`, as in the starter code.
- **Simulated rails:**
  - Card and EFT always approve.
  - The wallet declines when its balance is too low, and the balance stays unchanged.
  - BNPL declines totals above R20 000 and splits approved totals into 4 instalments. The split is done in whole cents and leftover cents go to the first instalments, so the instalments always add up to exactly the total: R0,31 becomes R0,08 + R0,08 + R0,08 + R0,07.
- **Free orders.** A product may cost R0,00 (for example a free sample). An order whose total is R0,00 owes nothing, so checkout completes it and marks it `PAID` without asking any rail to charge it, instead of the rail declining R0,00.
- **Order lifecycle.** An empty order cannot be checked out. A paid order is locked: no more items can be added and it cannot be charged twice.

## Capstone 1 feedback addressed

| Feedback | What changed |
|---|---|
| Tighten immutability on `Order` | All fields are `final`, items can only be read through an unmodifiable list, and a paid order is locked. |
| Inject and decouple presentation from services | `OrderService` receives its `OrderSummary` and `CheckoutService` receives its `PaymentProcessor` through their constructors. `Order` prints nothing. Everything is wired in `PayNestApplication`. |
| More edge-case tests (empty order, decimal rounding) | New tests for an empty order's total, checking out and paying an empty order, decimal rounding, and charging the rounded total. |
| Explain how the design supports future change | The design and "Adding a new rail" sections above. |

## Capstone 3 review addressed

| Review point | What changed |
|---|---|
| `PaymentMethod` must be an interface | `PaymentMethod` is now an interface (`processPayment`, `getPaymentType`). The shared amount check moved to the `AmountValidator` helper, which every rail calls. A test checks that `PaymentMethod` is an interface. |
| Free items reach payment as R0,00 and are declined | Rule: a R0,00 order owes nothing, so checkout completes it without calling any rail. Tested in `freeOrderCompletesWithoutChargingAnyRail`. |
| BNPL instalments for R0,31 add up to more than the total | Instalments are split in whole cents, with leftover cents on the first instalments, so they always add up to exactly the total. Tested for R0,31 and several other totals. |
| Settlement reporting should not grow rail by rail | `InstantSettlement` and `BankSettlement` extend `Settlement` and describe themselves; `PaymentProcessor` asks only `Settlement`. |

## Tests

| Test class | What it covers |
|---|---|
| `OrderItemTest` | Line totals, invalid quantity and missing product. |
| `OrderTest` | Totals, empty order, rounding, read-only items, OPEN/PAID status and locking, invoice output. |
| `PaymentMethodTest` | The brief's sample test, `PaymentMethod` is an interface, labels, shared validation on every rail, wallet balance and refunds, EFT reference, BNPL limit, BNPL instalments that always add up to the total, capability groups. |
| `PaymentProcessorTest` | Success and failure console messages, settlement description, missing payment method. |
| `CheckoutServiceTest` | The same order paid with all four rails, amount charged equals the order total, a free order completes without charging any rail, declined payment and retry, empty order, paying twice, missing inputs. |
| `TransactionTest` | `BigDecimal` amounts rounded to cents, `double` only at the boundary, bank normalisation, invalid input. |
| `RoutingConfigTest` | Default orders, normalised banks, read-only config, rejection of half-configured providers, bands above limits, unknown fallback providers and bad risk tiers. |
| `RoutingRulesTest` | Each rule's predicate and explanation, inclusive band boundaries, priority bands, the `RuleBook` layout, and a check that no rule always returns false. |
| `DefaultRoutingEngineTest` | Priority order (whatever the input order), tie-break and flipping it through config, R1000,00 / R5000,00 / R25000,00 boundaries, unsupported bank, every fallback path (provider down, coverage, limits, none usable, both down, recovery), and construction guards. |
| `ProviderCExtensionTest` | A test-only Provider C plugs in through config alone. |
| `ProviderSimulationTest` | Approval references, availability toggle, typed failures, limit boundary. |
| `BasicRiskEvaluatorTest` | Amount tier boundaries, velocity at the 3rd and 5th attempt, window edge inclusive / 1 ms outside, other banks ignored, max of signals, no double counting, threshold regression. |
| `DecisionLoggerTest` | Exactly one structured line per decision. |
| `RoutingScenariosTest` | The brief's three demo scenarios end to end, logging and history, HIGH risk still routed, demo `main` runs. |

## Project structure

```text
paynestsystem
├── pom.xml
├── README.md
├── docs
│   └── capstone-4-design-note.md
└── src
    ├── main/java/com/paynestsystem
    │   ├── app
    │   │   ├── PayNestApplication.java
    │   │   ├── RoutingDemo.java
    │   │   └── RoutingSetup.java
    │   ├── config
    │   │   ├── AmountBand.java
    │   │   ├── RiskConfig.java
    │   │   └── RoutingConfig.java
    │   ├── domain
    │   │   ├── Customer.java
    │   │   ├── Order.java
    │   │   ├── OrderItem.java
    │   │   ├── OrderStatus.java
    │   │   ├── Product.java
    │   │   └── Transaction.java
    │   ├── payment
    │   │   ├── PaymentMethod.java
    │   │   ├── AmountValidator.java
    │   │   ├── Settlement.java
    │   │   ├── InstantSettlement.java
    │   │   ├── BankSettlement.java
    │   │   ├── Refundable.java
    │   │   ├── CardPayment.java
    │   │   ├── EftPayment.java
    │   │   ├── WalletPayment.java
    │   │   ├── BuyNowPayLaterPayment.java
    │   │   └── PaymentProcessor.java
    │   ├── providers
    │   │   ├── PaymentProvider.java
    │   │   ├── BasePaymentProvider.java
    │   │   ├── ProviderA.java
    │   │   ├── ProviderB.java
    │   │   ├── ProcessingOutcome.java
    │   │   └── ProcessingResult.java
    │   ├── risk
    │   │   ├── RiskLevel.java
    │   │   ├── RiskEvaluator.java
    │   │   ├── RiskAssessment.java
    │   │   ├── BasicRiskEvaluator.java
    │   │   ├── TransactionHistory.java
    │   │   └── InMemoryTransactionHistory.java
    │   ├── routing
    │   │   ├── RoutingEngine.java
    │   │   ├── DefaultRoutingEngine.java
    │   │   ├── RouteDecision.java
    │   │   └── DecisionLogger.java
    │   ├── rules
    │   │   ├── RoutingRule.java
    │   │   ├── AbstractRoutingRule.java
    │   │   ├── RuleStage.java
    │   │   ├── BankSupportRule.java
    │   │   ├── AmountRoutingRule.java
    │   │   ├── FallbackRule.java
    │   │   └── RuleBook.java
    │   ├── service
    │   │   ├── CheckoutService.java
    │   │   ├── OrderService.java
    │   │   ├── OrderSummary.java
    │   │   ├── PaymentRoutingService.java
    │   │   └── RoutedAttempt.java
    │   └── util
    │       └── RandFormat.java
    └── test/java/com/paynestsystem
        ├── app
        │   └── RoutingScenariosTest.java
        ├── config
        │   └── RoutingConfigTest.java
        ├── domain
        │   ├── OrderItemTest.java
        │   ├── OrderTest.java
        │   └── TransactionTest.java
        ├── payment
        │   ├── PaymentMethodTest.java
        │   └── PaymentProcessorTest.java
        ├── providers
        │   └── ProviderSimulationTest.java
        ├── risk
        │   └── BasicRiskEvaluatorTest.java
        ├── routing
        │   ├── DecisionLoggerTest.java
        │   ├── DefaultRoutingEngineTest.java
        │   └── ProviderCExtensionTest.java
        ├── rules
        │   └── RoutingRulesTest.java
        └── service
            ├── CheckoutServiceTest.java
            └── RecordingPayment.java
```

## Author

Tshifhiwa Makherana


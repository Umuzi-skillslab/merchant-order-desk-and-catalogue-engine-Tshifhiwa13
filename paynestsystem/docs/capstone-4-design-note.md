# Capstone 4 design note: smart rails selection and transaction risk

For every payment attempt PayNest answers three questions: which rail, what risk, and why. This note gives the rule order, the policies behind it and two traces you can replay by hand. All numbers come from `RoutingConfig.paynestDefaults()` and `RiskConfig.paynestDefaults()`.

## The policy in numbers

| | Provider A (low-cost domestic) | Provider B (premium) |
|---|---|---|
| Banks reached | ABSA, CAPITEC, FNB, NEDBANK, STANDARD_BANK, TYMEBANK | ABSA, CAPITEC, DISCOVERY, FNB, INVESTEC, NEDBANK, STANDARD_BANK |
| Preferred (primary) band | up to R5000,00 | R1000,00 to R100000,00 |
| Hard upstream limit | R25000,00 | R100000,00 |
| Tie-break position | 1st (cheaper rail) | 2nd |
| Fallback position | 2nd | 1st (better uptime) |

All bounds are inclusive. Risk: amount MEDIUM from R10000,00 and HIGH from R50000,00; velocity counts attempts on the same bank in the 10 minutes ending at the attempt (this one included), MEDIUM from 3 and HIGH from 5. The overall level is the higher of the two.

## Rule priority: lower numbers run first

```mermaid
flowchart TD
    T[Transaction] --> G{"10 bank.supported-by-any-provider<br/>GATE"}
    G -- NO_MATCH --> U["No provider<br/>fallbackUsed=false<br/>reason names the bank"]
    G -- MATCH --> P["PRIMARY: all run, none skipped<br/>100 PROVIDER_A.bank-support<br/>101 PROVIDER_A.amount-band<br/>110 PROVIDER_B.bank-support<br/>111 PROVIDER_B.amount-band"]
    P --> Q{"Any provider with all its<br/>primary rules MATCH and up?"}
    Q -- "one" --> R1["That provider<br/>fallbackUsed=false"]
    Q -- "several" --> R2["Tie-break: first in providerPriority [A, B]<br/>fallbackUsed=false, reason says tie-break"]
    Q -- "none" --> F["FALLBACK, in order until one is usable<br/>200 PROVIDER_B.fallback<br/>201 PROVIDER_A.fallback"]
    F -- "MATCH and up" --> R3["That provider<br/>fallbackUsed=true"]
    F -- "none usable" --> R4["No provider<br/>fallbackUsed=true, reason lists why"]
```

Each stage owns a priority band (GATE 1-99, PRIMARY 100-199, FALLBACK 200-299). A rule outside its band, or two rules with the same priority, is rejected when the engine is built. So the order is total and never depends on the order of a list.

- **Gate:** a bank no provider reaches stops routing. Fallback rules do not run, so an unsupported bank can never come back as a "fallback".
- **Primary:** a provider *qualifies* when every primary rule that targets it matched and `isAvailable()` is true. Every primary rule runs, even after an earlier one fails, so the audit trail is complete.
- **Conflict policy:** if several providers qualify, the first in `providerPriority` wins and the reason says `Tie-break: ...`. Every wired provider must be in that list, otherwise the engine refuses to start. That is how there is no silent first-in-list default.
- **Fallback:** this stage runs only when the bank passed the gate and nothing qualified, and `fallbackUsed` is then always true. A fallback rule asks whether the provider can *technically* take the payment: it reaches the bank, and the amount is within the hard limit. The first matching provider that is up wins. If there is none, no provider is chosen, the flag is still true, and the reason lists what each candidate lacked.

## Example decision traces

**Trace 1: low amount, R200,00 to CAPITEC at 08:00:00Z, both providers up.**
Rules run: `bank.supported-by-any-provider:MATCH`, `PROVIDER_A.bank-support:MATCH`, `PROVIDER_A.amount-band:MATCH` (200 ≤ 5000), `PROVIDER_B.bank-support:MATCH`, `PROVIDER_B.amount-band:NO_MATCH` (200 < 1000). Only A qualifies, so the decision is **PROVIDER_A, fallbackUsed=false**. Risk: R200,00 is below R10000,00 (LOW) and this is 1 attempt on CAPITEC in the window (LOW), so **LOW**.

```text
[ROUTE] ts=2026-12-03T08:00:00Z bank=CAPITEC amount=R200,00 risk=LOW provider=PROVIDER_A fallback=false rules=[bank.supported-by-any-provider:MATCH, PROVIDER_A.bank-support:MATCH, PROVIDER_A.amount-band:MATCH, PROVIDER_B.bank-support:MATCH, PROVIDER_B.amount-band:NO_MATCH] reason="Routed to PROVIDER_A: bank CAPITEC is supported by PROVIDER_A and amount R200,00 is within the PROVIDER_A band (up to R5000,00). Not qualified: PROVIDER_B: amount R200,00 is below the PROVIDER_B band (R1000,00 to R100000,00)."
```

**Trace 2: fallback, R200,00 to CAPITEC at 08:02:00Z, Provider A marked down.**
The same five primary results as trace 1, but A is unavailable, so no provider qualifies. Fallback runs `PROVIDER_B.fallback:MATCH`: B reaches CAPITEC and R200,00 ≤ R100000,00, and B is up. The decision is **PROVIDER_B, fallbackUsed=true**. Risk: this is the 2nd CAPITEC attempt in the window (08:00 and 08:02), which is below 3, so **LOW**.

```text
[ROUTE] ts=2026-12-03T08:02:00Z bank=CAPITEC amount=R200,00 risk=LOW provider=PROVIDER_B fallback=true rules=[bank.supported-by-any-provider:MATCH, PROVIDER_A.bank-support:MATCH, PROVIDER_A.amount-band:MATCH, PROVIDER_B.bank-support:MATCH, PROVIDER_B.amount-band:NO_MATCH, PROVIDER_B.fallback:MATCH] reason="Fallback engaged because no primary provider qualified (PROVIDER_A: matched its primary rules but is unavailable; PROVIDER_B: amount R200,00 is below the PROVIDER_B band (R1000,00 to R100000,00)). Routed to PROVIDER_B by PROVIDER_B.fallback: PROVIDER_B can take it: reaches CAPITEC and R200,00 is within its limit of R100000,00."
```

For contrast, R300,00 to `BANK_ZERO` stops at the gate. The only entry is `bank.supported-by-any-provider:NO_MATCH`, and the result is no provider with `fallbackUsed=false`.

## Where Provider C plugs in

You add a `ProviderC` class (a few lines on top of `BasePaymentProvider`), add C's banks, band, limit and its place in `providerPriority` and `fallbackOrder` to the config, and add one entry to the provider list in `RoutingSetup`. `RuleBook` then gives C rules 120/121 and a fallback slot automatically. The engine, the rule classes, `RouteDecision`, the logger and the risk code do not change. `ProviderCExtensionTest` proves this with a provider that exists only in the test folder.

## Trade-offs

- **Composed rules instead of one decision method.** Each rule is one predicate with its own explanation. The engine only combines them. This costs a few more classes, but every decision can be explained rule by rule, and a new provider is configuration rather than another `else if`.
- **Separate preferred bands and hard limits.** One limit per provider would be simpler. Two numbers let us keep small payments off the expensive rail (the band) while still using that rail when it is the only way through (the limit). The config checks that each band ends at or below its limit.
- **Fallback is deliberately narrower than "anything goes".** It never sends to a bank a provider cannot reach, or above a provider's limit. When nothing fits, PayNest declines with a reason instead of guessing.
- **Velocity is keyed by bank.** `Transaction` has no customer or account id, so the bank is the only key available. In production this would be per account, and the `TransactionHistory` interface is where that change goes. Declined and unsupported attempts are recorded too, because repeated probing is exactly what velocity should notice.
- **Risk labels, it does not block.** The brief asks for a first-pass label so that downstream teams can prioritise reviews. Holding HIGH-risk payments is a policy call for risk and compliance; it would be one extra GATE rule, or a check in `PaymentRoutingService`.
- **Typed provider results.** `process` returns `ProcessingResult` (APPROVED, PROVIDER_UNAVAILABLE, BANK_NOT_SUPPORTED, AMOUNT_ABOVE_PROVIDER_LIMIT) instead of the skeleton's `boolean`, because a bare `false` cannot be audited.
- **Determinism over realism.** Time comes from the transaction timestamp, never the wall clock, and providers are simulations. As a result, every scenario in this note replays to exactly the same output.

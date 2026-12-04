package com.paynestsystem.routing;

import com.paynestsystem.app.RoutingSetup;
import com.paynestsystem.config.AmountBand;
import com.paynestsystem.config.RiskConfig;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.AmountRoutingRule;
import com.paynestsystem.rules.BankSupportRule;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleBook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks in the routing policy of {@link RoutingConfig#paynestDefaults()}:
 * <ul>
 *     <li>Provider A preferred up to R5000,00; Provider B preferred R1000,00 to R100000,00.</li>
 *     <li>Tie-break (R1000,00 to R5000,00 overlap): provider priority [A, B], so A.</li>
 *     <li>Fallback order [B, A], bounded by hard limits A R25000,00 and B R100000,00.</li>
 *     <li>Unsupported bank: no provider, fallbackUsed=false, fallback rules never run.</li>
 * </ul>
 */
class DefaultRoutingEngineTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");

    private RoutingSetup setup;
    private DefaultRoutingEngine engine;

    @BeforeEach
    void setUp() {
        setup = RoutingSetup.paynestDefaults(silent());
        engine = setup.engine();
    }

    // ---------- primary routing and priority ----------

    @Test
    void lowAmountGoesToTheCheapRailAndRecordsEveryRuleInPriorityOrder() {
        RouteDecision decision = engine.route(tx("200.00", "CAPITEC"));

        assertSame(setup.providerA(), decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of(
                "bank.supported-by-any-provider:MATCH",
                "PROVIDER_A.bank-support:MATCH",
                "PROVIDER_A.amount-band:MATCH",
                "PROVIDER_B.bank-support:MATCH",
                "PROVIDER_B.amount-band:NO_MATCH"), decision.getAppliedRules());
        assertTrue(decision.getReason().startsWith("Routed to PROVIDER_A"));
        assertTrue(decision.getReason().contains("amount R200,00 is below the PROVIDER_B band"));
    }

    @Test
    void highAmountGoesToThePremiumRail() {
        RouteDecision decision = engine.route(tx("20000.00", "FNB"));

        assertSame(setup.providerB(), decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("amount R20000,00 is above the PROVIDER_A band"));
    }

    @Test
    void bankOnlyReachedByProviderBGoesToB() {
        RouteDecision decision = engine.route(tx("3000.00", "DISCOVERY"));

        assertSame(setup.providerB(), decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("bank DISCOVERY is not supported by PROVIDER_A"));
    }

    @Test
    void rulesRunInPriorityOrderWhateverOrderTheyAreGivenIn() {
        List<RoutingRule> shuffled = new ArrayList<>(RuleBook.standardRules(setup.routingConfig()));
        Collections.reverse(shuffled);
        DefaultRoutingEngine reversed = new DefaultRoutingEngine(shuffled,
                List.of(setup.providerB(), setup.providerA()), setup.routingConfig());

        Transaction transaction = tx("200.00", "CAPITEC");
        assertEquals(engine.route(transaction).getAppliedRules(), reversed.route(transaction).getAppliedRules());
        assertEquals(List.of(10, 100, 101, 110, 111, 200, 201),
                reversed.getRulesInOrder().stream().map(RoutingRule::priority).toList());
    }

    // ---------- tie-break ----------

    @Test
    void whenBothProvidersQualifyConfiguredPriorityBreaksTheTieAndTheReasonSaysSo() {
        RouteDecision decision = engine.route(tx("2500.00", "FNB"));

        assertSame(setup.providerA(), decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getAppliedRules().contains("PROVIDER_A.amount-band:MATCH"));
        assertTrue(decision.getAppliedRules().contains("PROVIDER_B.amount-band:MATCH"));
        assertTrue(decision.getReason().contains(
                "Tie-break: PROVIDER_A, PROVIDER_B qualified; configured provider priority [PROVIDER_A, PROVIDER_B] puts PROVIDER_A first."));
    }

    @Test
    void flippingTheConfiguredPriorityFlipsTheTieBreak() {
        RoutingConfig bFirst = setup.routingConfig().toBuilder().providerPriority(ProviderB.ID, ProviderA.ID).build();
        RoutingSetup flipped = RoutingSetup.with(bFirst, RiskConfig.paynestDefaults(), silent());

        RouteDecision decision = flipped.engine().route(tx("2500.00", "FNB"));

        assertSame(flipped.providerB(), decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("puts PROVIDER_B first"));
    }

    @Test
    void tieBreakIsNotMentionedWhenOnlyOneProviderQualifies() {
        assertFalse(engine.route(tx("200.00", "CAPITEC")).getReason().contains("Tie-break"));
    }

    // ---------- threshold boundaries ----------

    @Test
    void providerABandIncludesExactlyR5000() {
        assertSame(setup.providerA(), engine.route(tx("5000.00", "FNB")).getSelectedProvider());
        assertSame(setup.providerB(), engine.route(tx("5000.01", "FNB")).getSelectedProvider());
    }

    @Test
    void providerBBandStartsAtExactlyR1000() {
        RouteDecision justBelow = engine.route(tx("999.99", "FNB"));
        RouteDecision atMinimum = engine.route(tx("1000.00", "FNB"));

        assertTrue(justBelow.getAppliedRules().contains("PROVIDER_B.amount-band:NO_MATCH"));
        assertTrue(atMinimum.getAppliedRules().contains("PROVIDER_B.amount-band:MATCH"));
    }

    @Test
    void changingAThresholdChangesTheDecision() {
        // Regression guard: if someone moves Provider A's ceiling, this goes red.
        RoutingConfig lowerCeiling = setup.routingConfig().toBuilder()
                .primaryAmountBand(ProviderA.ID, AmountBand.upTo(new BigDecimal("2000.00")))
                .build();
        RoutingSetup changed = RoutingSetup.with(lowerCeiling, RiskConfig.paynestDefaults(), silent());

        assertSame(setup.providerA(), engine.route(tx("2500.00", "FNB")).getSelectedProvider());
        assertSame(changed.providerB(), changed.engine().route(tx("2500.00", "FNB")).getSelectedProvider());
    }

    // ---------- unsupported bank ----------

    @Test
    void unsupportedBankHasNoProviderNoFallbackAndNamesTheMissingSupport() {
        RouteDecision decision = engine.route(tx("300.00", "BANK_ZERO"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.hasProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of("bank.supported-by-any-provider:NO_MATCH"), decision.getAppliedRules());
        assertTrue(decision.getReason().contains("bank BANK_ZERO is not supported by any configured provider"));
    }

    @Test
    void unsupportedBankIsNotRescuedByFallbackEvenWhenEveryProviderIsUp() {
        RouteDecision decision = engine.route(tx("2500.00", "UNKNOWN_BANK"));

        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getAppliedRules().stream().noneMatch(rule -> rule.contains(".fallback")));
    }

    @Test
    void bankIdentifiersAreMatchedCaseInsensitively() {
        assertSame(setup.providerA(), engine.route(tx("200.00", "  capitec ")).getSelectedProvider());
    }

    // ---------- fallback ----------

    @Test
    void preferredProviderDownEngagesFallbackWithReason() {
        setup.providerA().markDown();

        RouteDecision decision = engine.route(tx("200.00", "CAPITEC"));

        assertSame(setup.providerB(), decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals("PROVIDER_B.fallback:MATCH", last(decision.getAppliedRules()));
        assertTrue(decision.getReason().startsWith("Fallback engaged because no primary provider qualified"));
        assertTrue(decision.getReason().contains("PROVIDER_A: matched its primary rules but is unavailable"));
    }

    @Test
    void bankOnlyReachedByTheExpensiveRailUsesFallbackForSmallAmounts() {
        RouteDecision decision = engine.route(tx("200.00", "INVESTEC"));

        assertSame(setup.providerB(), decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("amount R200,00 is below the PROVIDER_B band"));
    }

    @Test
    void fallbackTriesProvidersInConfiguredOrderAndExplainsTheSkippedOne() {
        RouteDecision decision = engine.route(tx("20000.00", "TYMEBANK"));

        assertSame(setup.providerA(), decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals(List.of("PROVIDER_B.fallback:NO_MATCH", "PROVIDER_A.fallback:MATCH"),
                decision.getAppliedRules().subList(5, 7));
        assertTrue(decision.getReason().contains("Skipped earlier fallback: PROVIDER_B cannot take it: bank TYMEBANK is not supported"));
    }

    @Test
    void fallbackRespectsProviderLimitsAtTheBoundary() {
        assertSame(setup.providerA(), engine.route(tx("25000.00", "TYMEBANK")).getSelectedProvider());

        RouteDecision overLimit = engine.route(tx("25000.01", "TYMEBANK"));
        assertNull(overLimit.getSelectedProvider());
        assertTrue(overLimit.isFallbackUsed());
        assertTrue(overLimit.getReason().contains("above its limit of R25000,00"));
    }

    @Test
    void fallbackEngagedButNoProviderCanTakeAnAmountAboveEveryLimit() {
        RouteDecision decision = engine.route(tx("150000.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("No provider chosen"));
    }

    @Test
    void fallbackSkipsAMatchingProviderThatIsDown() {
        setup.providerA().markDown();

        RouteDecision decision = engine.route(tx("200.00", "TYMEBANK"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals("PROVIDER_A.fallback:MATCH", last(decision.getAppliedRules()));
        assertTrue(decision.getReason().contains("PROVIDER_A can take it: reaches TYMEBANK"));
        assertTrue(decision.getReason().contains("but it is unavailable"));
    }

    @Test
    void bothProvidersDownMeansFallbackWithNoProvider() {
        setup.providerA().markDown();
        setup.providerB().markDown();

        RouteDecision decision = engine.route(tx("2500.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
    }

    @Test
    void recoveredProviderIsPreferredAgain() {
        setup.providerA().markDown();
        assertTrue(engine.route(tx("200.00", "CAPITEC")).isFallbackUsed());

        setup.providerA().markUp();
        RouteDecision decision = engine.route(tx("200.00", "CAPITEC"));

        assertSame(setup.providerA(), decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
    }

    // ---------- construction guards (no silent defaults) ----------

    @Test
    void rejectsTwoRulesWithTheSamePriority() {
        RoutingConfig config = setup.routingConfig();
        List<RoutingRule> clash = List.of(
                BankSupportRule.anyProvider(10, config),
                BankSupportRule.forProvider(100, ProviderA.ID, config),
                new AmountRoutingRule(100, ProviderB.ID, config));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(clash, providers(), config));
        assertTrue(error.getMessage().contains("share priority 100"));
    }

    @Test
    void rejectsARuleThatTargetsAProviderThatIsNotWired() {
        RoutingConfig config = setup.routingConfig();
        RoutingConfig onlyA = RoutingConfig.builder()
                .providerPriority(ProviderA.ID)
                .supportedBanks(ProviderA.ID, "FNB")
                .primaryAmountBand(ProviderA.ID, AmountBand.upTo(new BigDecimal("5000.00")))
                .providerLimit(ProviderA.ID, new BigDecimal("25000.00"))
                .build();

        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(
                RuleBook.standardRules(config), List.of(setup.providerA()), onlyA));
    }

    @Test
    void rejectsAProviderMissingFromTheTieBreakOrder() {
        RoutingConfig onlyA = RoutingConfig.builder()
                .providerPriority(ProviderA.ID)
                .supportedBanks(ProviderA.ID, "FNB")
                .primaryAmountBand(ProviderA.ID, AmountBand.upTo(new BigDecimal("5000.00")))
                .providerLimit(ProviderA.ID, new BigDecimal("25000.00"))
                .build();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(RuleBook.standardRules(onlyA), providers(), onlyA));
        assertTrue(error.getMessage().contains("tie-break is undefined"));
    }

    @Test
    void rejectsANullTransaction() {
        assertThrows(NullPointerException.class, () -> engine.route(null));
    }

    // ---------- helpers ----------

    private List<PaymentProvider> providers() {
        return List.of(setup.providerA(), setup.providerB());
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, NOW);
    }

    private static String last(List<String> items) {
        return items.get(items.size() - 1);
    }

    private static PrintStream silent() {
        return new PrintStream(OutputStream.nullOutputStream());
    }
}
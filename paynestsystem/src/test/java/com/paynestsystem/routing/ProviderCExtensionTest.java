package com.paynestsystem.routing;

import com.paynestsystem.config.AmountBand;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.BasePaymentProvider;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.RuleBook;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "PayNest signs Provider C next month": proves where a new provider plugs in.
 * <p>
 * Provider C exists only in this test folder. Adding it took a provider class and configuration
 * entries; the engine, the rule classes, RuleBook and RouteDecision did not change.
 */
class ProviderCExtensionTest {

    /** Hypothetical new rail: an African Bank specialist for mid-size payments. */
    static final class ProviderC extends BasePaymentProvider {
        static final String ID = "PROVIDER_C";

        ProviderC(Set<String> banks, BigDecimal limit) {
            super(ID, "PC", banks, limit);
        }
    }

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");

    private final RoutingConfig withC = RoutingConfig.paynestDefaults().toBuilder()
            .providerPriority(ProviderA.ID, ProviderB.ID, ProviderC.ID)
            .fallbackOrder(ProviderB.ID, ProviderA.ID, ProviderC.ID)
            .supportedBanks(ProviderC.ID, "AFRICAN_BANK", "FNB")
            .primaryAmountBand(ProviderC.ID, AmountBand.between(new BigDecimal("100.00"), new BigDecimal("20000.00")))
            .providerLimit(ProviderC.ID, new BigDecimal("20000.00"))
            .build();

    private final ProviderA providerA = new ProviderA(withC.supportedBanks(ProviderA.ID), withC.providerLimit(ProviderA.ID));
    private final ProviderB providerB = new ProviderB(withC.supportedBanks(ProviderB.ID), withC.providerLimit(ProviderB.ID));
    private final ProviderC providerC = new ProviderC(withC.supportedBanks(ProviderC.ID), withC.providerLimit(ProviderC.ID));
    private final List<PaymentProvider> providers = List.of(providerA, providerB, providerC);
    private final DefaultRoutingEngine engine = new DefaultRoutingEngine(RuleBook.standardRules(withC), providers, withC);

    @Test
    void newBankBecomesRoutableThroughProviderC() {
        RouteDecision decision = engine.route(tx("500.00", "AFRICAN_BANK"));

        assertSame(providerC, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getAppliedRules().contains("PROVIDER_C.bank-support:MATCH"));
        assertTrue(decision.getAppliedRules().contains("PROVIDER_C.amount-band:MATCH"));
    }

    @Test
    void providerCRulesSlotInAfterTheExistingProviders() {
        assertEquals(List.of(10, 100, 101, 110, 111, 120, 121, 200, 201, 202),
                engine.getRulesInOrder().stream().map(rule -> rule.priority()).toList());
    }

    @Test
    void existingDecisionsAreUnchangedUntilTheTieBreakSaysOtherwise() {
        // R2500,00 to FNB: A, B and C all qualify; priority [A, B, C] still picks A.
        RouteDecision decision = engine.route(tx("2500.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("PROVIDER_A, PROVIDER_B, PROVIDER_C qualified"));
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, NOW);
    }
}
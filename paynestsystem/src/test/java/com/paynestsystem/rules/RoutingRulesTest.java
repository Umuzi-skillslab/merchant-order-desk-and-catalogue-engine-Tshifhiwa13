package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each rule's predicate, on its own, against the default configuration. */
class RoutingRulesTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");
    private final RoutingConfig config = RoutingConfig.paynestDefaults();

    @Test
    void amountRuleBoundariesAreInclusive() {
        AmountRoutingRule ruleA = new AmountRoutingRule(101, ProviderA.ID, config);
        AmountRoutingRule ruleB = new AmountRoutingRule(111, ProviderB.ID, config);

        assertTrue(ruleA.matches(tx("0.01", "FNB")));
        assertTrue(ruleA.matches(tx("5000.00", "FNB")));
        assertFalse(ruleA.matches(tx("5000.01", "FNB")));

        assertFalse(ruleB.matches(tx("999.99", "FNB")));
        assertTrue(ruleB.matches(tx("1000.00", "FNB")));
        assertTrue(ruleB.matches(tx("100000.00", "FNB")));
        assertFalse(ruleB.matches(tx("100000.01", "FNB")));
    }

    @Test
    void amountRuleExplainsWhichSideOfTheBandTheAmountFellOn() {
        AmountRoutingRule ruleB = new AmountRoutingRule(111, ProviderB.ID, config);

        assertEquals("amount R200,00 is below the PROVIDER_B band (R1000,00 to R100000,00)", ruleB.explain(tx("200.00", "FNB")));
        assertEquals("amount R2000,00 is within the PROVIDER_B band (R1000,00 to R100000,00)", ruleB.explain(tx("2000.00", "FNB")));
        assertEquals("amount R200000,00 is above the PROVIDER_B band (R1000,00 to R100000,00)", ruleB.explain(tx("200000.00", "FNB")));
    }

    @Test
    void bankGateAcceptsAnyBankReachedByAtLeastOneProvider() {
        BankSupportRule gate = BankSupportRule.anyProvider(10, config);

        assertTrue(gate.matches(tx("100.00", "TYMEBANK")));
        assertTrue(gate.matches(tx("100.00", "INVESTEC")));
        assertFalse(gate.matches(tx("100.00", "BANK_ZERO")));
        assertEquals(RuleStage.GATE, gate.stage());
        assertEquals(Optional.empty(), gate.targetProvider());
    }

    @Test
    void providerBankRuleUsesThatProvidersAllowList() {
        BankSupportRule ruleA = BankSupportRule.forProvider(100, ProviderA.ID, config);

        assertTrue(ruleA.matches(tx("100.00", "TYMEBANK")));
        assertFalse(ruleA.matches(tx("100.00", "INVESTEC")));
        assertEquals("PROVIDER_A.bank-support", ruleA.id());
        assertEquals(Optional.of(ProviderA.ID), ruleA.targetProvider());
    }

    @Test
    void fallbackRuleNeedsBothBankCoverageAndTheHardLimit() {
        FallbackRule fallbackA = new FallbackRule(201, ProviderA.ID, config);

        assertTrue(fallbackA.matches(tx("25000.00", "TYMEBANK")));
        assertFalse(fallbackA.matches(tx("25000.01", "TYMEBANK")));
        assertFalse(fallbackA.matches(tx("100.00", "INVESTEC")));
    }

    @Test
    void noRuleAlwaysReturnsFalse() {
        for (RoutingRule rule : RuleBook.standardRules(config)) {
            boolean matchesSomething = rule.matches(tx("2000.00", "FNB"))
                    || rule.matches(tx("200.00", "TYMEBANK"))
                    || rule.matches(tx("200.00", "INVESTEC"));
            assertTrue(matchesSomething, rule.id() + " never matched any sample transaction");
        }
    }

    @Test
    void priorityMustSitInsideTheStageBand() {
        assertThrows(IllegalArgumentException.class, () -> new AmountRoutingRule(10, ProviderA.ID, config));
        assertThrows(IllegalArgumentException.class, () -> new FallbackRule(150, ProviderA.ID, config));
        assertThrows(IllegalArgumentException.class, () -> BankSupportRule.anyProvider(100, config));
    }

    @Test
    void ruleBookLaysOutGatePrimaryFallbackInOrder() {
        List<RoutingRule> rules = RuleBook.standardRules(config);

        assertEquals(List.of(
                "bank.supported-by-any-provider",
                "PROVIDER_A.bank-support", "PROVIDER_A.amount-band",
                "PROVIDER_B.bank-support", "PROVIDER_B.amount-band",
                "PROVIDER_B.fallback", "PROVIDER_A.fallback"),
                rules.stream().map(RoutingRule::id).toList());
        assertEquals(List.of(10, 100, 101, 110, 111, 200, 201), rules.stream().map(RoutingRule::priority).toList());
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, NOW);
    }
}

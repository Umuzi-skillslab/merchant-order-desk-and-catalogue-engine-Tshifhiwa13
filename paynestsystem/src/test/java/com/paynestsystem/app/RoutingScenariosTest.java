package com.paynestsystem.app;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProcessingResult;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.service.RoutedAttempt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The brief's demonstration, as assertions: the default wiring runs the three required scenarios
 * (low amount, unsupported bank, fallback) end to end through risk, routing and the audit log.
 */
class RoutingScenariosTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");

    private ByteArrayOutputStream log;
    private RoutingSetup setup;

    @BeforeEach
    void setUp() {
        log = new ByteArrayOutputStream();
        setup = RoutingSetup.paynestDefaults(new PrintStream(log, true));
    }

    @Test
    void scenarioLowAmountRoutesToProviderAWithLowRisk() {
        RoutedAttempt attempt = setup.service().decide(tx("200.00", "CAPITEC", NOW));

        assertEquals("PROVIDER_A", attempt.decision().selectedProviderId());
        assertFalse(attempt.decision().isFallbackUsed());
        assertEquals(RiskLevel.LOW, attempt.risk().level());

        ProcessingResult result = attempt.decision().getSelectedProvider().process(attempt.transaction());
        assertTrue(result.isApproved());
    }

    @Test
    void scenarioUnsupportedBankChoosesNoProviderAndDoesNotUseFallback() {
        RoutedAttempt attempt = setup.service().decide(tx("300.00", "BANK_ZERO", NOW));

        assertEquals("NONE", attempt.decision().selectedProviderId());
        assertFalse(attempt.decision().isFallbackUsed());
        assertTrue(attempt.decision().getReason().contains("BANK_ZERO is not supported"));
    }

    @Test
    void scenarioFallbackWhenPreferredProviderIsDown() {
        setup.providerA().markDown();

        RoutedAttempt attempt = setup.service().decide(tx("200.00", "CAPITEC", NOW));

        assertEquals("PROVIDER_B", attempt.decision().selectedProviderId());
        assertTrue(attempt.decision().isFallbackUsed());
        assertTrue(attempt.decision().getReason().contains("Fallback engaged because no primary provider qualified"));
    }

    @Test
    void everyDecisionWritesOneLogLineAndIsRecordedForVelocity() {
        setup.service().decide(tx("200.00", "CAPITEC", NOW));
        setup.service().decide(tx("300.00", "BANK_ZERO", NOW.plusSeconds(1)));
        RoutedAttempt third = setup.service().decide(tx("250.00", "CAPITEC", NOW.plusSeconds(2)));
        RoutedAttempt fourth = setup.service().decide(tx("260.00", "CAPITEC", NOW.plusSeconds(3)));

        assertEquals(4, log.toString().lines().filter(line -> line.startsWith("[ROUTE] ")).count());
        assertEquals(2, third.risk().attemptsInWindow());
        assertEquals(RiskLevel.MEDIUM, fourth.risk().level());
    }

    @Test
    void highRiskIsLabelledButStillRouted() {
        RoutedAttempt attempt = setup.service().decide(tx("60000.00", "INVESTEC", NOW));

        assertEquals(RiskLevel.HIGH, attempt.risk().level());
        assertEquals("PROVIDER_B", attempt.decision().selectedProviderId());
    }

    @Test
    void demoMainRunsWithoutErrors() {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true));
        try {
            RoutingDemo.main(new String[0]);
        } finally {
            System.setOut(original);
        }
        String output = buffer.toString();
        assertTrue(output.contains("=== 1. Low amount"));
        assertTrue(output.contains("=== 2. Unsupported bank"));
        assertTrue(output.contains("=== 3. Fallback"));
        assertTrue(output.contains("attempt 5 -> risk HIGH"));
    }

    private static Transaction tx(String amount, String bank, Instant at) {
        return new Transaction(new BigDecimal(amount), bank, at);
    }
}
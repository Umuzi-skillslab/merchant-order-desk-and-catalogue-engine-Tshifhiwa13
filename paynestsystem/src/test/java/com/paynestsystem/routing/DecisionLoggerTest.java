package com.paynestsystem.routing;

import com.paynestsystem.app.RoutingSetup;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.service.RoutedAttempt;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecisionLoggerTest {

    @Test
    void writesExactlyOneStructuredLinePerDecision() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        RoutingSetup setup = RoutingSetup.paynestDefaults(new PrintStream(buffer, true));

        setup.service().decide(new Transaction(new BigDecimal("200.00"), "CAPITEC", Instant.parse("2026-12-03T08:00:00Z")));

        String output = buffer.toString().trim();
        assertEquals(1, output.lines().count());
        assertTrue(output.startsWith("[ROUTE] ts=2026-12-03T08:00:00Z bank=CAPITEC amount=R200,00 risk=LOW "
                + "provider=PROVIDER_A fallback=false rules=[bank.supported-by-any-provider:MATCH, "));
        assertTrue(output.contains(" reason=\"Routed to PROVIDER_A: "));
        assertTrue(output.endsWith("\""));
    }

    @Test
    void unsupportedBankLineShowsNoProvider() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        RoutingSetup setup = RoutingSetup.paynestDefaults(new PrintStream(buffer, true));

        RoutedAttempt attempt = setup.service().decide(
                new Transaction(new BigDecimal("300.00"), "BANK_ZERO", Instant.parse("2026-12-03T08:00:00Z")));

        String line = new DecisionLogger(new PrintStream(new ByteArrayOutputStream()))
                .format(attempt.transaction(), attempt.risk(), attempt.decision());
        assertTrue(line.contains("provider=NONE fallback=false rules=[bank.supported-by-any-provider:NO_MATCH]"));
        assertEquals(line, buffer.toString().trim());
    }
}

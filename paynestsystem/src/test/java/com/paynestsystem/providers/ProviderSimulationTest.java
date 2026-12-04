package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderSimulationTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");
    private final ProviderA provider = new ProviderA(Set.of("FNB", "CAPITEC"), new BigDecimal("25000.00"));

    @Test
    void approvesWithSequentialReferences() {
        ProcessingResult first = provider.process(tx("100.00", "FNB"));
        ProcessingResult second = provider.process(tx("100.00", "CAPITEC"));

        assertTrue(first.isApproved());
        assertEquals("PA-000001", first.reference());
        assertEquals("PA-000002", second.reference());
        assertEquals(ProviderA.ID, first.providerId());
    }

    @Test
    void outageIsATypedFailureAndCanBeToggled() {
        provider.markDown();
        assertFalse(provider.isAvailable());

        ProcessingResult result = provider.process(tx("100.00", "FNB"));
        assertEquals(ProcessingOutcome.PROVIDER_UNAVAILABLE, result.outcome());
        assertNull(result.reference());

        provider.markUp();
        assertTrue(provider.process(tx("100.00", "FNB")).isApproved());
    }

    @Test
    void refusesABankItDoesNotReach() {
        assertEquals(ProcessingOutcome.BANK_NOT_SUPPORTED, provider.process(tx("100.00", "INVESTEC")).outcome());
    }

    @Test
    void refusesAnAmountAboveItsLimitButAcceptsTheLimitItself() {
        assertTrue(provider.process(tx("25000.00", "FNB")).isApproved());
        ProcessingResult over = provider.process(tx("25000.01", "FNB"));
        assertEquals(ProcessingOutcome.AMOUNT_ABOVE_PROVIDER_LIMIT, over.outcome());
        assertTrue(over.message().contains("R25000,00"));
    }

    @Test
    void outageIsReportedBeforeAnyOtherProblem() {
        provider.markDown();
        assertEquals(ProcessingOutcome.PROVIDER_UNAVAILABLE, provider.process(tx("99999.00", "INVESTEC")).outcome());
    }

    @Test
    void resultMustBeConsistent() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProcessingResult("X", ProcessingOutcome.APPROVED, null, "no reference"));
        assertThrows(IllegalArgumentException.class,
                () -> new ProcessingResult("X", ProcessingOutcome.PROVIDER_UNAVAILABLE, "REF", "down"));
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, NOW);
    }
}


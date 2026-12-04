package com.paynestsystem.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");

    @Test
    void amountIsHeldAsBigDecimalRoundedToCents() {
        Transaction transaction = new Transaction(new BigDecimal("10.005"), "FNB", NOW);

        assertEquals(new BigDecimal("10.01"), transaction.getAmount());
    }

    @Test
    void doubleOnlyEntersAtTheBoundaryAndKeepsItsDecimalValue() {
        assertEquals(new BigDecimal("0.10"), Transaction.fromBoundary(0.1, "FNB", NOW).getAmount());
        assertThrows(IllegalArgumentException.class, () -> Transaction.fromBoundary(Double.NaN, "FNB", NOW));
    }

    @Test
    void bankIsTrimmedAndUpperCased() {
        assertEquals("STANDARD_BANK", new Transaction(BigDecimal.TEN, " standard_bank ", NOW).getBank());
    }

    @Test
    void rejectsZeroNegativeAndSubCentAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.ZERO, "FNB", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("-1.00"), "FNB", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("0.004"), "FNB", NOW));
    }

    @Test
    void rejectsMissingBankAmountOrTimestamp() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, " ", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, null, NOW));
        assertThrows(NullPointerException.class, () -> new Transaction(null, "FNB", NOW));
        assertThrows(NullPointerException.class, () -> new Transaction(BigDecimal.TEN, "FNB", null));
    }
}

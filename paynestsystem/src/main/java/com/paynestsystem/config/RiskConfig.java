package com.paynestsystem.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;

/**
 * The first-pass risk policy: amount tiers and a velocity (frequency) window.
 * <p>
 * Every {@code RiskLevel} the evaluator returns can be recomputed by hand from these five numbers
 * and the transaction's amount, bank and timestamp. All thresholds are inclusive ("from").
 *
 * @param mediumAmountFrom     amounts at or above this are at least MEDIUM
 * @param highAmountFrom       amounts at or above this are HIGH
 * @param velocityWindow       how far back attempts on the same bank are counted
 * @param mediumAttemptsFrom   this many attempts in the window (this one included) is at least MEDIUM
 * @param highAttemptsFrom     this many attempts in the window (this one included) is HIGH
 */
public record RiskConfig(
        BigDecimal mediumAmountFrom,
        BigDecimal highAmountFrom,
        Duration velocityWindow,
        int mediumAttemptsFrom,
        int highAttemptsFrom) {

    public RiskConfig {
        Objects.requireNonNull(mediumAmountFrom, "mediumAmountFrom is required");
        Objects.requireNonNull(highAmountFrom, "highAmountFrom is required");
        Objects.requireNonNull(velocityWindow, "velocityWindow is required");
        if (mediumAmountFrom.signum() <= 0 || mediumAmountFrom.compareTo(highAmountFrom) >= 0) {
            throw new IllegalArgumentException("amount tiers must satisfy 0 < mediumAmountFrom < highAmountFrom");
        }
        if (velocityWindow.isNegative() || velocityWindow.isZero()) {
            throw new IllegalArgumentException("velocityWindow must be positive");
        }
        if (mediumAttemptsFrom < 2 || mediumAttemptsFrom >= highAttemptsFrom) {
            throw new IllegalArgumentException("attempt tiers must satisfy 2 <= mediumAttemptsFrom < highAttemptsFrom");
        }
    }

    /** PayNest's first-pass risk policy, agreed with risk and compliance for this programme. */
    public static RiskConfig paynestDefaults() {
        return new RiskConfig(
                // R10000,00 and above needs a second look before funds move.
                new BigDecimal("10000.00"),
                // R50000,00 and above is HIGH on amount alone.
                new BigDecimal("50000.00"),
                // Velocity looks back 10 minutes on the same bank.
                Duration.ofMinutes(10),
                // A 3rd attempt on the same bank inside 10 minutes is MEDIUM (repeated retries).
                3,
                // A 5th attempt on the same bank inside 10 minutes is HIGH (looks like automated retrying).
                5);
    }
}
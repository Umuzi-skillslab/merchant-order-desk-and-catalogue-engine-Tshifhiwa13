package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

import java.time.Instant;

/**
 * Earlier payment attempts, used for velocity (frequency) checks.
 * <p>
 * Keyed by bank because a {@link Transaction} carries no customer or account id; see the design
 * note for this trade-off.
 */
public interface TransactionHistory {

    /** Records an attempt, whatever its routing outcome (declined attempts are still attempts). */
    void record(Transaction transaction);

    /**
     * @return how many recorded attempts on {@code bank} have a timestamp in
     * {@code [fromInclusive, toInclusive]}
     */
    int countAttempts(String bank, Instant fromInclusive, Instant toInclusive);
}

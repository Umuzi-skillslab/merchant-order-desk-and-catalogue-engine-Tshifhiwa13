package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Simple in-memory history for the demo and tests. Not persistent; a real deployment would back
 * this with a store that expires entries older than the velocity window.
 */
public class InMemoryTransactionHistory implements TransactionHistory {

    private final List<Transaction> attempts = new ArrayList<>();

    @Override
    public synchronized void record(Transaction transaction) {
        attempts.add(Objects.requireNonNull(transaction, "transaction is required"));
    }

    @Override
    public synchronized int countAttempts(String bank, Instant fromInclusive, Instant toInclusive) {
        int count = 0;
        for (Transaction attempt : attempts) {
            Instant at = attempt.getTimestamp();
            if (attempt.getBank().equals(bank) && !at.isBefore(fromInclusive) && !at.isAfter(toInclusive)) {
                count++;
            }
        }
        return count;
    }
}

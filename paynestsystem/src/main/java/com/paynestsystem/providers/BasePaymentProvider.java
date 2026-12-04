package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.RandFormat;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared, honest simulation of an upstream processor. No network calls are made; instead the
 * simulation behaves the way a real rail would at the points routing cares about
 * The checks run in that order, so a provider that is down reports that first, the way a real
 * outage would hide every other answer.
 */
public abstract class BasePaymentProvider implements PaymentProvider {

    private final String id;
    private final String referencePrefix;
    private final Set<String> supportedBanks;
    private final BigDecimal limit;
    private final AtomicInteger sequence = new AtomicInteger();
    private volatile boolean available = true;

    protected BasePaymentProvider(String id, String referencePrefix, Set<String> supportedBanks, BigDecimal limit) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.referencePrefix = Objects.requireNonNull(referencePrefix, "referencePrefix is required");
        this.supportedBanks = Set.copyOf(supportedBanks);
        this.limit = Objects.requireNonNull(limit, "limit is required");
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    /** Simulates an outage: routing stops choosing this provider and calls fail as unavailable. */
    public void markDown() {
        available = false;
    }

    /** Ends a simulated outage. */
    public void markUp() {
        available = true;
    }

    @Override
    public ProcessingResult process(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction is required");
        if (!available) {
            return ProcessingResult.failed(id, ProcessingOutcome.PROVIDER_UNAVAILABLE, id + " is unavailable");
        }
        if (!supportedBanks.contains(transaction.getBank())) {
            return ProcessingResult.failed(id, ProcessingOutcome.BANK_NOT_SUPPORTED,
                    id + " has no connection to " + transaction.getBank());
        }
        if (transaction.getAmount().compareTo(limit) > 0) {
            return ProcessingResult.failed(id, ProcessingOutcome.AMOUNT_ABOVE_PROVIDER_LIMIT,
                    RandFormat.rand(transaction.getAmount()) + " is above the " + id + " limit of " + RandFormat.rand(limit));
        }
        String reference = String.format("%s-%06d", referencePrefix, sequence.incrementAndGet());
        return ProcessingResult.approved(id, reference,
                id + " approved " + RandFormat.rand(transaction.getAmount()) + " to " + transaction.getBank());
    }

    @Override
    public String toString() {
        return id;
    }
}


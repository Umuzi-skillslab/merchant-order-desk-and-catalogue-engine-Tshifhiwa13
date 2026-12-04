package com.paynestsystem.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/**
 * One bank-scoped payment attempt: the unit that is routed to a provider and risk-scored.
 */
public final class Transaction {

    /** Money is held to cents, the smallest unit a South African rail settles. */
    public static final int MONEY_SCALE = 2;

    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    /**
     * @param amount    the amount in Rand; must be greater than zero
     * @param bank      the bank identifier, e.g. {@code CAPITEC}; must not be blank
     * @param timestamp when the attempt was made; must not be null
     */
    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        Objects.requireNonNull(amount, "amount is required");
        Objects.requireNonNull(timestamp, "timestamp is required");
        if (bank == null || bank.isBlank()) {
            throw new IllegalArgumentException("bank is required");
        }
        BigDecimal rounded = amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (rounded.signum() <= 0) {
            throw new IllegalArgumentException("amount must be greater than R0,00 but was " + amount);
        }
        this.amount = rounded;
        this.bank = normaliseBank(bank);
        this.timestamp = timestamp;
    }

    /**
     * The one place a {@code double} may enter the routing domain. {@link BigDecimal#valueOf(double)}
     * uses the double's shortest decimal form, so {@code 0.1} becomes exactly {@code 0.10}.
     */
    public static Transaction fromBoundary(double amount, String bank, Instant timestamp) {
        if (!Double.isFinite(amount)) {
            throw new IllegalArgumentException("amount must be a finite number");
        }
        return new Transaction(BigDecimal.valueOf(amount), bank, timestamp);
    }

    /**
     * Normalises a bank identifier the same way everywhere (transactions and configuration).
     *
     * @param bank a raw bank identifier
     * @return the trimmed, upper-case identifier
     */
    public static String normaliseBank(String bank) {
        return bank.trim().toUpperCase(Locale.ROOT);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getBank() {
        return bank;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Transaction[amount=" + amount + ", bank=" + bank + ", timestamp=" + timestamp + "]";
    }
}

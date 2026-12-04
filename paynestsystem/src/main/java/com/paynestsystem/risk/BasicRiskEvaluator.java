package com.paynestsystem.risk;

import com.paynestsystem.config.RiskConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.RandFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public class BasicRiskEvaluator implements RiskEvaluator {

    private final RiskConfig config;
    private final TransactionHistory history;

    public BasicRiskEvaluator(RiskConfig config, TransactionHistory history) {
        this.config = Objects.requireNonNull(config, "config is required");
        this.history = Objects.requireNonNull(history, "history is required");
    }

    @Override
    public RiskAssessment assess(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction is required");

        BigDecimal amount = transaction.getAmount();
        RiskLevel amountLevel = amountLevel(amount);
        String amountReason = "amount " + RandFormat.rand(amount) + " -> " + amountLevel
                + " (MEDIUM from " + RandFormat.rand(config.mediumAmountFrom())
                + ", HIGH from " + RandFormat.rand(config.highAmountFrom()) + ")";

        Instant to = transaction.getTimestamp();
        Instant from = to.minus(config.velocityWindow());
        int attempts = history.countAttempts(transaction.getBank(), from, to) + 1;
        RiskLevel velocityLevel = velocityLevel(attempts);
        String velocityReason = attempts + " attempt(s) on " + transaction.getBank() + " in the "
                + config.velocityWindow().toMinutes() + "-minute window ending " + to + " -> " + velocityLevel
                + " (MEDIUM from " + config.mediumAttemptsFrom() + ", HIGH from " + config.highAttemptsFrom() + ")";

        return new RiskAssessment(amountLevel.max(velocityLevel), amountLevel, velocityLevel, attempts,
                List.of(amountReason, velocityReason));
    }

    private RiskLevel amountLevel(BigDecimal amount) {
        if (amount.compareTo(config.highAmountFrom()) >= 0) {
            return RiskLevel.HIGH;
        }
        if (amount.compareTo(config.mediumAmountFrom()) >= 0) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private RiskLevel velocityLevel(int attempts) {
        if (attempts >= config.highAttemptsFrom()) {
            return RiskLevel.HIGH;
        }
        if (attempts >= config.mediumAttemptsFrom()) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }
}

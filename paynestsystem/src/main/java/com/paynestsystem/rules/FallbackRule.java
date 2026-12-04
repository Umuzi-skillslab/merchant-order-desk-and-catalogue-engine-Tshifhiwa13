package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.RandFormat;

import java.math.BigDecimal;
import java.util.Set;

/**
 * FALLBACK: the provider can technically take the transaction even though it is not the
 * preferred rail: it reaches the bank and the amount is within its hard upstream limit.
 * <p>
 * The engine only runs fallback rules when the bank passed the gate and no provider qualified
 * as primary. Fallback rules run in priority order, which {@link RuleBook} derives from
 * {@link RoutingConfig#getFallbackOrder()}; the first one that matches and whose provider is up wins.
 */
public class FallbackRule extends AbstractRoutingRule {

    private final String providerId;
    private final Set<String> supportedBanks;
    private final BigDecimal limit;

    public FallbackRule(int priority, String providerId, RoutingConfig config) {
        super(providerId + ".fallback", RuleStage.FALLBACK, priority, providerId);
        this.providerId = providerId;
        this.supportedBanks = config.supportedBanks(providerId);
        this.limit = config.providerLimit(providerId);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return supportedBanks.contains(transaction.getBank())
                && transaction.getAmount().compareTo(limit) <= 0;
    }

    @Override
    public String explain(Transaction transaction) {
        if (!supportedBanks.contains(transaction.getBank())) {
            return providerId + " cannot take it: bank " + transaction.getBank() + " is not supported";
        }
        String amount = RandFormat.rand(transaction.getAmount());
        if (transaction.getAmount().compareTo(limit) > 0) {
            return providerId + " cannot take it: " + amount + " is above its limit of " + RandFormat.rand(limit);
        }
        return providerId + " can take it: reaches " + transaction.getBank() + " and " + amount
                + " is within its limit of " + RandFormat.rand(limit);
    }
}

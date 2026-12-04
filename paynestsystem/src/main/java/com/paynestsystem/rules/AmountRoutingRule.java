package com.paynestsystem.rules;

import com.paynestsystem.config.AmountBand;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.RandFormat;

/**
 * PRIMARY: the amount falls inside the provider's preferred band (inclusive bounds), as set by
 * {@link RoutingConfig#primaryAmountBand(String)}. This is the rule that keeps small payments
 * off expensive rails.
 */
public class AmountRoutingRule extends AbstractRoutingRule {

    private final String providerId;
    private final AmountBand band;

    public AmountRoutingRule(int priority, String providerId, RoutingConfig config) {
        super(providerId + ".amount-band", RuleStage.PRIMARY, priority, providerId);
        this.providerId = providerId;
        this.band = config.primaryAmountBand(providerId);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return band.contains(transaction.getAmount());
    }

    @Override
    public String explain(Transaction transaction) {
        String amount = "amount " + RandFormat.rand(transaction.getAmount());
        String bandText = "the " + providerId + " band (" + band.describe() + ")";
        if (band.isBelowMinimum(transaction.getAmount())) {
            return amount + " is below " + bandText;
        }
        if (band.isAboveMaximum(transaction.getAmount())) {
            return amount + " is above " + bandText;
        }
        return amount + " is within " + bandText;
    }
}

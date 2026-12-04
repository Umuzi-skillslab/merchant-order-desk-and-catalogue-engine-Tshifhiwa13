package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.util.Set;
import java.util.TreeSet;

/**
 * Checks the transaction's bank against an allow-list taken from {@link RoutingConfig}.
 * <p>
 * Two forms, one predicate:
 * <ul>
 *     <li>{@link #anyProvider} is a GATE: the bank must be reached by at least one configured
 *     provider. If it fails, the transaction is unsupported and no fallback is attempted.</li>
 *     <li>{@link #forProvider} is PRIMARY: the bank must be reached by that specific provider.</li>
 * </ul>
 */
public class BankSupportRule extends AbstractRoutingRule {

    /** Rule id of the gate form. */
    public static final String GATE_ID = "bank.supported-by-any-provider";

    private final Set<String> supportedBanks;
    private final String scope;

    private BankSupportRule(String id, RuleStage stage, int priority, String targetProvider,
                            Set<String> supportedBanks, String scope) {
        super(id, stage, priority, targetProvider);
        this.supportedBanks = Set.copyOf(supportedBanks);
        this.scope = scope;
    }

    /** GATE: the bank is reached by at least one provider in the configuration. */
    public static BankSupportRule anyProvider(int priority, RoutingConfig config) {
        return new BankSupportRule(GATE_ID, RuleStage.GATE, priority, null,
                config.allSupportedBanks(), "any configured provider");
    }

    /** PRIMARY: the bank is reached by the given provider. */
    public static BankSupportRule forProvider(int priority, String providerId, RoutingConfig config) {
        return new BankSupportRule(providerId + ".bank-support", RuleStage.PRIMARY, priority, providerId,
                config.supportedBanks(providerId), providerId);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return supportedBanks.contains(transaction.getBank());
    }

    @Override
    public String explain(Transaction transaction) {
        if (matches(transaction)) {
            return "bank " + transaction.getBank() + " is supported by " + scope;
        }
        return "bank " + transaction.getBank() + " is not supported by " + scope
                + " (supported: " + String.join(", ", new TreeSet<>(supportedBanks)) + ")";
    }
}


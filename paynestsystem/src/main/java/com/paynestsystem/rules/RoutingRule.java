package com.paynestsystem.rules;

import com.paynestsystem.domain.Transaction;

import java.util.Optional;

public interface RoutingRule {

    /**
     * @param transaction the transaction being routed
     * @return true if this rule's predicate holds for the transaction
     */
    boolean matches(Transaction transaction);

    /**
     * Lower numbers run first. Must sit inside the band of {@link #stage()}.
     *
     * @return priority value for ordering rules
     */
    int priority();

    /**
     * @return a stable identifier recorded in {@code RouteDecision.getAppliedRules()}, e.g. {@code PROVIDER_A.amount-band}
     */
    String id();

    /**
     * @return the stage this rule belongs to
     */
    RuleStage stage();

    /**
     * @return the provider this rule is about, or empty for a GATE rule
     */
    Optional<String> targetProvider();

    /**
     * A plain-language sentence saying what the rule found for this transaction, whether it
     * matched or not. Used verbatim in decision reasons.
     *
     * @param transaction the transaction being routed
     * @return e.g. {@code amount R200,00 is below the PROVIDER_B band (R1000,00 to R100000,00)}
     */
    String explain(Transaction transaction);
}


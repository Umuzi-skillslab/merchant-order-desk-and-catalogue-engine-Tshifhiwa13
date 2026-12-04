package com.paynestsystem.rules;

import java.util.Objects;
import java.util.Optional;

/**
 * Shared wiring for rules: id, stage, priority and target provider, validated once.
 */
public abstract class AbstractRoutingRule implements RoutingRule {

    protected final int priority;
    private final String id;
    private final RuleStage stage;
    private final String targetProvider;

    /**
     * @param id             stable identifier for audit
     * @param stage          the stage the rule belongs to
     * @param priority       must be inside the stage's priority band
     * @param targetProvider the provider the rule speaks about; {@code null} only for GATE rules
     */
    protected AbstractRoutingRule(String id, RuleStage stage, int priority, String targetProvider) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.stage = Objects.requireNonNull(stage, "stage is required");
        if (!stage.accepts(priority)) {
            throw new IllegalArgumentException("Rule " + id + " has priority " + priority + ", outside the "
                    + stage + " band " + stage.lowestPriority() + "-" + stage.highestPriority());
        }
        if ((stage == RuleStage.GATE) != (targetProvider == null)) {
            throw new IllegalArgumentException("Rule " + id
                    + ": GATE rules have no target provider; PRIMARY and FALLBACK rules must have one");
        }
        this.priority = priority;
        this.targetProvider = targetProvider;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public RuleStage stage() {
        return stage;
    }

    @Override
    public Optional<String> targetProvider() {
        return Optional.ofNullable(targetProvider);
    }

    @Override
    public String toString() {
        return id + "(p" + priority + ")";
    }
}


package com.paynestsystem.rules;

public enum RuleStage {

    /** A failing gate rule stops routing: no provider, no fallback. */
    GATE(1, 99),
    /** All primary rules for a provider must match (and the provider be up) for it to qualify. */
    PRIMARY(100, 199),
    /** Runs only when no provider qualified; the first matching, available provider is used. */
    FALLBACK(200, 299);

    private final int lowestPriority;
    private final int highestPriority;

    RuleStage(int lowestPriority, int highestPriority) {
        this.lowestPriority = lowestPriority;
        this.highestPriority = highestPriority;
    }

    public int lowestPriority() {
        return lowestPriority;
    }

    public int highestPriority() {
        return highestPriority;
    }

    public boolean accepts(int priority) {
        return priority >= lowestPriority && priority <= highestPriority;
    }
}
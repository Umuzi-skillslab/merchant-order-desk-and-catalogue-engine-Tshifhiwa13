package com.paynestsystem.risk;

/**
 * Coarse risk classification for a transaction, in increasing order of concern.
 */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH;

    /** @return the more severe of the two levels */
    public RiskLevel max(RiskLevel other) {
        return compareTo(other) >= 0 ? this : other;
    }
}


package com.paynestsystem.risk;

import java.util.List;
import java.util.Objects;

/**
 * A risk level plus the signals behind it, so a reviewer can recompute it by hand.
 *
 * @param level             the overall level: the higher of the two signal levels
 * @param amountLevel       the level from the amount tiers alone
 * @param velocityLevel     the level from the attempt count alone
 * @param attemptsInWindow  attempts on this bank inside the window, this one included
 * @param reasons           one plain-language sentence per signal
 */
public record RiskAssessment(
        RiskLevel level,
        RiskLevel amountLevel,
        RiskLevel velocityLevel,
        int attemptsInWindow,
        List<String> reasons) {

    public RiskAssessment {
        Objects.requireNonNull(level, "level is required");
        Objects.requireNonNull(amountLevel, "amountLevel is required");
        Objects.requireNonNull(velocityLevel, "velocityLevel is required");
        reasons = List.copyOf(reasons);
        if (level != amountLevel.max(velocityLevel)) {
            throw new IllegalArgumentException("level must be the higher of the amount and velocity levels");
        }
    }
}
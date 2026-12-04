package com.paynestsystem.config;

import com.paynestsystem.util.RandFormat;

import java.math.BigDecimal;

/**
 * An amount range with inclusive bounds; either bound may be {@code null} (open-ended).
 * <p>
 * Both bounds are inclusive on purpose: "up to R5000,00" includes R5000,00 and
 * "from R1000,00" includes R1000,00. The boundary tests lock this in.
 *
 * @param minInclusive lowest amount in the band, or {@code null} for no minimum
 * @param maxInclusive highest amount in the band, or {@code null} for no maximum
 */
public record AmountBand(BigDecimal minInclusive, BigDecimal maxInclusive) {

    public AmountBand {
        if (minInclusive != null && maxInclusive != null && minInclusive.compareTo(maxInclusive) > 0) {
            throw new IllegalArgumentException("band minimum " + minInclusive + " is above maximum " + maxInclusive);
        }
    }

    public static AmountBand upTo(BigDecimal maxInclusive) {
        return new AmountBand(null, maxInclusive);
    }

    public static AmountBand from(BigDecimal minInclusive) {
        return new AmountBand(minInclusive, null);
    }

    public static AmountBand between(BigDecimal minInclusive, BigDecimal maxInclusive) {
        return new AmountBand(minInclusive, maxInclusive);
    }

    public boolean isBelowMinimum(BigDecimal amount) {
        return minInclusive != null && amount.compareTo(minInclusive) < 0;
    }

    public boolean isAboveMaximum(BigDecimal amount) {
        return maxInclusive != null && amount.compareTo(maxInclusive) > 0;
    }

    public boolean contains(BigDecimal amount) {
        return !isBelowMinimum(amount) && !isAboveMaximum(amount);
    }

    /** @return e.g. {@code R1000,00 to R100000,00} or {@code up to R5000,00} */
    public String describe() {
        if (minInclusive == null && maxInclusive == null) {
            return "any amount";
        }
        if (minInclusive == null) {
            return "up to " + RandFormat.rand(maxInclusive);
        }
        if (maxInclusive == null) {
            return "from " + RandFormat.rand(minInclusive);
        }
        return RandFormat.rand(minInclusive) + " to " + RandFormat.rand(maxInclusive);
    }
}

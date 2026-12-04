package com.paynestsystem.providers;

/**
 * Typed outcome of a provider call, so callers never have to guess what {@code false} meant.
 */
public enum ProcessingOutcome {
    /** The provider accepted the payment and returned a reference. */
    APPROVED,
    /** The provider is switched off (outage or maintenance window). */
    PROVIDER_UNAVAILABLE,
    /** The provider has no connection to the transaction's bank. */
    BANK_NOT_SUPPORTED,
    /** The amount is above the most the provider accepts in one transaction. */
    AMOUNT_ABOVE_PROVIDER_LIMIT
}


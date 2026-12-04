package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;

/**
 * An upstream payment processor (a "rail") that PayNest can route a transaction to.
 */
public interface PaymentProvider {

    /**
     * @return the stable identifier used in configuration, rules, reasons and logs, e.g. {@code PROVIDER_A}
     */
    String id();

    /**
     * Attempts to process the transaction through this provider.
     *
     * @param transaction the transaction to process
     * @return the typed outcome; never {@code null}
     */
    ProcessingResult process(Transaction transaction);

    /**
     * @return true if this provider is currently available for routing
     */
    boolean isAvailable();
}


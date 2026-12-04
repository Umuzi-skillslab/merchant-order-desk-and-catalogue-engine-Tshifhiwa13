package com.paynestsystem.providers;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Provider B: PayNest's premium rail.
 * <p>
 * Wider bank coverage (including Investec and Discovery), the higher upstream limit and the
 * better uptime agreement, but a flat fee that makes small payments expensive. Its policy lives
 * in {@code RoutingConfig}; this class only names the provider and its reference format.
 */
public class ProviderB extends BasePaymentProvider {

    /** Stable id used in configuration, rule ids, reasons and logs. */
    public static final String ID = "PROVIDER_B";

    public ProviderB(Set<String> supportedBanks, BigDecimal limit) {
        super(ID, "PB", supportedBanks, limit);
    }
}


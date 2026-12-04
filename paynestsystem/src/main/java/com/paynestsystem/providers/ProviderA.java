package com.paynestsystem.providers;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Provider A: PayNest's low-cost domestic rail.
 * <p>
 * Cheapest for small payments, reaches TymeBank, but has a lower upstream limit and the weaker
 * uptime agreement. Its policy (banks, preferred amounts, limit) lives in {@code RoutingConfig};
 * this class only names the provider and its reference format.
 */
public class ProviderA extends BasePaymentProvider {

    /** Stable id used in configuration, rule ids, reasons and logs. */
    public static final String ID = "PROVIDER_A";

    public ProviderA(Set<String> supportedBanks, BigDecimal limit) {
        super(ID, "PA", supportedBanks, limit);
    }
}
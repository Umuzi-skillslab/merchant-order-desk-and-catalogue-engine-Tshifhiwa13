package com.paynestsystem.config;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * All routing policy in one immutable object: which banks each provider reaches, which amounts
 * each provider is preferred for, each provider's hard upstream limit, the tie-break order and
 * the fallback order.
 * <p>
 * Nothing in the rules or the engine holds a business number. Changing policy means changing
 * this object (or building a different one), never editing a rule class. Every value in
 * {@link #paynestDefaults()} carries a comment that explains it.
 * <p>
 * Built with {@link #builder()}. {@link Builder#build()} validates the policy as a whole, so a
 * half-configured provider fails at start-up instead of producing odd decisions at run time.
 */
public final class RoutingConfig {

    private final List<String> providerPriority;
    private final List<String> fallbackOrder;
    private final Map<String, Set<String>> supportedBanks;
    private final Map<String, AmountBand> primaryAmountBands;
    private final Map<String, BigDecimal> providerLimits;

    private RoutingConfig(Builder builder) {
        this.providerPriority = List.copyOf(builder.providerPriority);
        this.fallbackOrder = List.copyOf(builder.fallbackOrder);
        Map<String, Set<String>> banks = new LinkedHashMap<>();
        builder.supportedBanks.forEach((provider, set) -> banks.put(provider, Collections.unmodifiableSet(new TreeSet<>(set))));
        this.supportedBanks = Collections.unmodifiableMap(banks);
        this.primaryAmountBands = Collections.unmodifiableMap(new LinkedHashMap<>(builder.primaryAmountBands));
        this.providerLimits = Collections.unmodifiableMap(new LinkedHashMap<>(builder.providerLimits));
    }

    /**
     * PayNest's routing policy for Provider A and Provider B.
     * <p>
     * Provider A is the low-cost domestic rail: cheapest per transaction for small payments, but
     * with a lower upstream limit and lower uptime. Provider B is the premium rail: wider bank
     * coverage and the better uptime agreement, but a fee structure that makes small payments
     * expensive, so it is only preferred from R1000,00 upwards.
     */
    public static RoutingConfig paynestDefaults() {
        return builder()
                // Tie-break when more than one provider qualifies (R1000,00 to R5000,00 overlap):
                // Provider A first because it is the cheaper rail for the same payment.
                .providerPriority(ProviderA.ID, ProviderB.ID)
                // Fallback order when no provider qualifies on preference:
                // Provider B first because it has the higher uptime agreement.
                .fallbackOrder(ProviderB.ID, ProviderA.ID)
                // Provider A's network: the big four, Capitec and TymeBank (digital-bank partner).
                .supportedBanks(ProviderA.ID, "ABSA", "CAPITEC", "FNB", "NEDBANK", "STANDARD_BANK", "TYMEBANK")
                // Provider B's network: the big four, Capitec, plus private banks Investec and Discovery.
                .supportedBanks(ProviderB.ID, "ABSA", "CAPITEC", "DISCOVERY", "FNB", "INVESTEC", "NEDBANK", "STANDARD_BANK")
                // Provider A is preferred up to R5000,00; above that its percentage fee overtakes B's.
                .primaryAmountBand(ProviderA.ID, AmountBand.upTo(new BigDecimal("5000.00")))
                // Provider B is preferred from R1000,00 (its flat fee makes smaller payments expensive)
                // up to its upstream limit.
                .primaryAmountBand(ProviderB.ID, AmountBand.between(new BigDecimal("1000.00"), new BigDecimal("100000.00")))
                // Hard upstream limits: the most each provider will accept in one transaction.
                // Fallback may use a provider outside its preferred band, but never above this.
                .providerLimit(ProviderA.ID, new BigDecimal("25000.00"))
                .providerLimit(ProviderB.ID, new BigDecimal("100000.00"))
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /** @return a builder pre-filled with this policy, for small variations (tests, a new provider) */
    public Builder toBuilder() {
        Builder builder = new Builder();
        builder.providerPriority.addAll(providerPriority);
        builder.fallbackOrder.addAll(fallbackOrder);
        supportedBanks.forEach((provider, banks) -> builder.supportedBanks.put(provider, new LinkedHashSet<>(banks)));
        builder.primaryAmountBands.putAll(primaryAmountBands);
        builder.providerLimits.putAll(providerLimits);
        return builder;
    }

    /** @return provider ids in tie-break order (earlier wins when several qualify) */
    public List<String> getProviderPriority() {
        return providerPriority;
    }

    /** @return provider ids in the order fallback tries them */
    public List<String> getFallbackOrder() {
        return fallbackOrder;
    }

    /** @return the banks the given provider can reach (empty for an unknown provider) */
    public Set<String> supportedBanks(String providerId) {
        return supportedBanks.getOrDefault(providerId, Set.of());
    }

    /** @return every bank reached by at least one configured provider */
    public Set<String> allSupportedBanks() {
        Set<String> all = new TreeSet<>();
        supportedBanks.values().forEach(all::addAll);
        return Collections.unmodifiableSet(all);
    }

    /** @return the amounts for which the provider is the preferred (primary) rail */
    public AmountBand primaryAmountBand(String providerId) {
        return require(primaryAmountBands, providerId, "primary amount band");
    }

    /** @return the most the provider accepts in one transaction */
    public BigDecimal providerLimit(String providerId) {
        return require(providerLimits, providerId, "provider limit");
    }

    private static <T> T require(Map<String, T> map, String providerId, String what) {
        T value = map.get(providerId);
        if (value == null) {
            throw new IllegalArgumentException("No " + what + " configured for provider " + providerId);
        }
        return value;
    }

    /** Collects policy values; {@link #build()} validates them together. */
    public static final class Builder {

        private final List<String> providerPriority = new ArrayList<>();
        private final List<String> fallbackOrder = new ArrayList<>();
        private final Map<String, Set<String>> supportedBanks = new LinkedHashMap<>();
        private final Map<String, AmountBand> primaryAmountBands = new LinkedHashMap<>();
        private final Map<String, BigDecimal> providerLimits = new LinkedHashMap<>();

        private Builder() {
        }

        public Builder providerPriority(String... providerIds) {
            providerPriority.clear();
            providerPriority.addAll(List.of(providerIds));
            return this;
        }

        public Builder fallbackOrder(String... providerIds) {
            fallbackOrder.clear();
            fallbackOrder.addAll(List.of(providerIds));
            return this;
        }

        public Builder supportedBanks(String providerId, String... banks) {
            Set<String> normalised = new LinkedHashSet<>();
            for (String bank : banks) {
                normalised.add(Transaction.normaliseBank(bank));
            }
            supportedBanks.put(providerId, normalised);
            return this;
        }

        public Builder primaryAmountBand(String providerId, AmountBand band) {
            primaryAmountBands.put(providerId, band);
            return this;
        }

        public Builder providerLimit(String providerId, BigDecimal limit) {
            providerLimits.put(providerId, limit);
            return this;
        }

        /**
         * @return the validated policy
         * @throws IllegalArgumentException if any provider is half-configured or the orders disagree
         */
        public RoutingConfig build() {
            if (providerPriority.isEmpty()) {
                throw new IllegalArgumentException("providerPriority must list at least one provider");
            }
            requireNoDuplicates("providerPriority", providerPriority);
            requireNoDuplicates("fallbackOrder", fallbackOrder);
            for (String provider : providerPriority) {
                Set<String> banks = supportedBanks.get(provider);
                if (banks == null || banks.isEmpty()) {
                    throw new IllegalArgumentException("Provider " + provider + " has no supported banks");
                }
                AmountBand band = primaryAmountBands.get(provider);
                if (band == null) {
                    throw new IllegalArgumentException("Provider " + provider + " has no primary amount band");
                }
                BigDecimal limit = providerLimits.get(provider);
                if (limit == null || limit.signum() <= 0) {
                    throw new IllegalArgumentException("Provider " + provider + " needs a provider limit above zero");
                }
                if (band.maxInclusive() == null || band.maxInclusive().compareTo(limit) > 0) {
                    throw new IllegalArgumentException("Provider " + provider
                            + " primary band must end at or below its provider limit " + limit);
                }
            }
            for (String provider : fallbackOrder) {
                if (!providerPriority.contains(provider)) {
                    throw new IllegalArgumentException("fallbackOrder names " + provider
                            + ", which is not in providerPriority");
                }
            }
            for (String configured : supportedBanks.keySet()) {
                if (!providerPriority.contains(configured)) {
                    throw new IllegalArgumentException("Provider " + configured
                            + " is configured but missing from providerPriority, so its tie-break position is undefined");
                }
            }
            return new RoutingConfig(this);
        }

        private static void requireNoDuplicates(String name, List<String> ids) {
            if (new LinkedHashSet<>(ids).size() != ids.size()) {
                throw new IllegalArgumentException(name + " lists a provider more than once: " + ids);
            }
        }
    }
}

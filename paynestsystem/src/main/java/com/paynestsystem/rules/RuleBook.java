package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;

import java.util.ArrayList;
import java.util.List;

public final class RuleBook {

    /** The single gate runs before everything else. */
    static final int GATE_BANK_SUPPORT = 10;
    /** First priority used by provider rules. */
    static final int PRIMARY_BASE = RuleStage.PRIMARY.lowestPriority();
    /** Each provider gets a block of ten primary priorities: room for new rule types per provider. */
    static final int PRIMARY_BLOCK = 10;
    /** First priority used by fallback rules. */
    static final int FALLBACK_BASE = RuleStage.FALLBACK.lowestPriority();

    private RuleBook() {
        // factory: no instances
    }

    /**
     * @param config the validated routing policy
     * @return the rules in priority order
     */
    public static List<RoutingRule> standardRules(RoutingConfig config) {
        List<RoutingRule> rules = new ArrayList<>();
        rules.add(BankSupportRule.anyProvider(GATE_BANK_SUPPORT, config));

        List<String> providers = config.getProviderPriority();
        if (PRIMARY_BASE + PRIMARY_BLOCK * providers.size() > RuleStage.PRIMARY.highestPriority() + 1) {
            throw new IllegalArgumentException("Too many providers for the PRIMARY priority band: " + providers.size());
        }
        for (int i = 0; i < providers.size(); i++) {
            String provider = providers.get(i);
            int block = PRIMARY_BASE + PRIMARY_BLOCK * i;
            rules.add(BankSupportRule.forProvider(block, provider, config));
            rules.add(new AmountRoutingRule(block + 1, provider, config));
        }

        List<String> fallbackOrder = config.getFallbackOrder();
        for (int j = 0; j < fallbackOrder.size(); j++) {
            rules.add(new FallbackRule(FALLBACK_BASE + j, fallbackOrder.get(j), config));
        }
        return List.copyOf(rules);
    }
}


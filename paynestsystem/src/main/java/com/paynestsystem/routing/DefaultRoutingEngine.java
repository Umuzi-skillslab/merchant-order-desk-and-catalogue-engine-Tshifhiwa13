package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleStage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class DefaultRoutingEngine implements RoutingEngine {

    static final String MATCH = "MATCH";
    static final String NO_MATCH = "NO_MATCH";

    private final List<RoutingRule> rules;
    private final Map<String, PaymentProvider> providers;
    private final List<String> providerPriority;

    /**
     * @param rules     the rule set, in any order
     * @param providers every provider that rules may target
     * @param config    supplies the tie-break order
     * @throws IllegalArgumentException if the rules, providers and configuration disagree
     */
    public DefaultRoutingEngine(List<RoutingRule> rules, List<PaymentProvider> providers, RoutingConfig config) {
        Objects.requireNonNull(rules, "rules are required");
        Objects.requireNonNull(providers, "providers are required");
        Objects.requireNonNull(config, "config is required");
        if (rules.isEmpty() || providers.isEmpty()) {
            throw new IllegalArgumentException("the engine needs at least one rule and one provider");
        }
        this.providers = indexById(providers);
        this.providerPriority = List.copyOf(config.getProviderPriority());
        if (!new HashSet<>(providerPriority).equals(this.providers.keySet())) {
            throw new IllegalArgumentException("providerPriority " + providerPriority
                    + " must list exactly the wired providers " + this.providers.keySet()
                    + "; otherwise the tie-break is undefined");
        }
        List<RoutingRule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.comparingInt(RoutingRule::priority));
        validateRules(sorted);
        this.rules = List.copyOf(sorted);
    }

    /** @return the rules in the order they run */
    public List<RoutingRule> getRulesInOrder() {
        return rules;
    }

    @Override
    public RouteDecision route(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction is required");
        List<String> applied = new ArrayList<>();

        // Stage 1: gates. The first failure ends routing; fallback never runs for these.
        for (RoutingRule gate : rulesIn(RuleStage.GATE)) {
            if (!run(gate, transaction, applied)) {
                return new RouteDecision(null,
                        "Not routed: " + gate.explain(transaction)
                                + ". No provider was chosen and fallback does not apply to unsupported transactions.",
                        applied, false);
            }
        }

        // Stage 2: primary rules, all of them, grouped by the provider they speak about.
        Map<String, List<RoutingRule>> matched = new LinkedHashMap<>();
        Map<String, List<RoutingRule>> failed = new LinkedHashMap<>();
        for (RoutingRule rule : rulesIn(RuleStage.PRIMARY)) {
            String target = rule.targetProvider().orElseThrow();
            boolean ok = run(rule, transaction, applied);
            (ok ? matched : failed).computeIfAbsent(target, key -> new ArrayList<>()).add(rule);
        }

        List<String> qualified = new ArrayList<>();
        List<String> notQualified = new ArrayList<>();
        for (String providerId : providerPriority) {
            boolean available = providers.get(providerId).isAvailable();
            if (failed.containsKey(providerId)) {
                notQualified.add(providerId + ": " + explainAll(failed.get(providerId), transaction)
                        + (available ? "" : " (and it is unavailable)"));
            } else if (!matched.containsKey(providerId)) {
                notQualified.add(providerId + ": has no primary rules, so it is only used as a fallback");
            } else if (!available) {
                notQualified.add(providerId + ": matched its primary rules but is unavailable");
            } else {
                qualified.add(providerId);
            }
        }

        if (!qualified.isEmpty()) {
            return primaryDecision(transaction, qualified, notQualified, matched, applied);
        }

        // Stage 3: fallback. Only reached when the bank is supported and no provider qualified.
        String whyFallback = "no primary provider qualified (" + String.join("; ", notQualified) + ")";
        List<String> fallbackNotes = new ArrayList<>();
        for (RoutingRule rule : rulesIn(RuleStage.FALLBACK)) {
            PaymentProvider provider = providers.get(rule.targetProvider().orElseThrow());
            if (!run(rule, transaction, applied)) {
                fallbackNotes.add(rule.explain(transaction));
            } else if (!provider.isAvailable()) {
                fallbackNotes.add(rule.explain(transaction) + ", but it is unavailable");
            } else {
                String skipped = fallbackNotes.isEmpty() ? "" : " Skipped earlier fallback: " + String.join("; ", fallbackNotes) + ".";
                return new RouteDecision(provider,
                        "Fallback engaged because " + whyFallback + ". Routed to " + provider.id()
                                + " by " + rule.id() + ": " + rule.explain(transaction) + "." + skipped,
                        applied, true);
            }
        }
        String tried = fallbackNotes.isEmpty() ? "no fallback rules are configured" : String.join("; ", fallbackNotes);
        return new RouteDecision(null,
                "Fallback engaged because " + whyFallback + ". No provider chosen: " + tried + ".",
                applied, true);
    }

    private RouteDecision primaryDecision(Transaction transaction, List<String> qualified, List<String> notQualified,
                                          Map<String, List<RoutingRule>> matched, List<String> applied) {
        String chosenId = qualified.get(0);
        StringBuilder reason = new StringBuilder("Routed to ").append(chosenId).append(": ")
                .append(explainAll(matched.get(chosenId), transaction)).append('.');
        if (qualified.size() > 1) {
            reason.append(" Tie-break: ").append(String.join(", ", qualified))
                    .append(" qualified; configured provider priority ").append(providerPriority)
                    .append(" puts ").append(chosenId).append(" first.");
        }
        if (!notQualified.isEmpty()) {
            reason.append(" Not qualified: ").append(String.join("; ", notQualified)).append('.');
        }
        return new RouteDecision(providers.get(chosenId), reason.toString(), applied, false);
    }

    private static boolean run(RoutingRule rule, Transaction transaction, List<String> applied) {
        boolean matched = rule.matches(transaction);
        applied.add(rule.id() + ":" + (matched ? MATCH : NO_MATCH));
        return matched;
    }

    private static String explainAll(List<RoutingRule> rules, Transaction transaction) {
        return rules.stream().map(rule -> rule.explain(transaction)).collect(Collectors.joining(" and "));
    }

    private List<RoutingRule> rulesIn(RuleStage stage) {
        return rules.stream().filter(rule -> rule.stage() == stage).toList();
    }

    private static Map<String, PaymentProvider> indexById(List<PaymentProvider> providers) {
        Map<String, PaymentProvider> byId = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            Objects.requireNonNull(provider, "providers must not contain null");
            if (byId.put(provider.id(), provider) != null) {
                throw new IllegalArgumentException("two providers share the id " + provider.id());
            }
        }
        return byId;
    }

    private void validateRules(List<RoutingRule> sorted) {
        Set<Integer> priorities = new HashSet<>();
        Set<String> ids = new HashSet<>();
        for (RoutingRule rule : sorted) {
            Objects.requireNonNull(rule, "rules must not contain null");
            if (!priorities.add(rule.priority())) {
                throw new IllegalArgumentException("two rules share priority " + rule.priority()
                        + "; priorities must be unique so the order is never ambiguous");
            }
            if (!ids.add(rule.id())) {
                throw new IllegalArgumentException("two rules share the id " + rule.id());
            }
            if (!rule.stage().accepts(rule.priority())) {
                throw new IllegalArgumentException("rule " + rule.id() + " priority " + rule.priority()
                        + " is outside the " + rule.stage() + " band");
            }
            rule.targetProvider().ifPresent(target -> {
                if (!providers.containsKey(target)) {
                    throw new IllegalArgumentException("rule " + rule.id() + " targets unknown provider " + target);
                }
            });
        }
    }
}

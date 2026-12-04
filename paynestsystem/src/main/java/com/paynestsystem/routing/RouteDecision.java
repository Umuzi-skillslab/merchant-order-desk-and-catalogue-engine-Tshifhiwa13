package com.paynestsystem.routing;

import com.paynestsystem.providers.PaymentProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class RouteDecision {

    private final PaymentProvider selectedProvider;
    private final String reason;
    private final List<String> appliedRules;
    private final boolean fallbackUsed;

    public RouteDecision(
            PaymentProvider selectedProvider,
            String reason,
            List<String> appliedRules,
            boolean fallbackUsed) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("a decision always needs a reason");
        }
        this.selectedProvider = selectedProvider;
        this.reason = reason;
        this.appliedRules = appliedRules != null
                ? new ArrayList<>(appliedRules)
                : new ArrayList<>();
        this.fallbackUsed = fallbackUsed;
    }

    /** @return the chosen provider, or {@code null} when none was chosen */
    public PaymentProvider getSelectedProvider() {
        return selectedProvider;
    }

    /** @return the chosen provider, if any */
    public Optional<PaymentProvider> selectedProvider() {
        return Optional.ofNullable(selectedProvider);
    }

    /** @return the chosen provider's id, or {@code NONE} */
    public String selectedProviderId() {
        return selectedProvider == null ? "NONE" : selectedProvider.id();
    }

    public boolean hasProvider() {
        return selectedProvider != null;
    }

    public String getReason() {
        return reason;
    }

    public List<String> getAppliedRules() {
        return Collections.unmodifiableList(appliedRules);
    }

    public boolean isFallbackUsed() {
        return fallbackUsed;
    }

    @Override
    public String toString() {
        return "RouteDecision[provider=" + selectedProviderId() + ", fallbackUsed=" + fallbackUsed
                + ", appliedRules=" + appliedRules + ", reason=" + reason + "]";
    }
}

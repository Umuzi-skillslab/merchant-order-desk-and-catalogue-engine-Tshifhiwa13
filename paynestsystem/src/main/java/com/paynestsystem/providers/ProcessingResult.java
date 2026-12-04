package com.paynestsystem.providers;

import java.util.Objects;

/**
 * What a provider said about one transaction.
 *
 * @param providerId the provider that answered
 * @param outcome    approved, or the typed reason it was not
 * @param reference  the provider's reference for an approved payment; {@code null} otherwise
 * @param message    a human-readable explanation
 */
public record ProcessingResult(String providerId, ProcessingOutcome outcome, String reference, String message) {

    public ProcessingResult {
        Objects.requireNonNull(providerId, "providerId is required");
        Objects.requireNonNull(outcome, "outcome is required");
        Objects.requireNonNull(message, "message is required");
        if ((outcome == ProcessingOutcome.APPROVED) != (reference != null)) {
            throw new IllegalArgumentException("an approved result needs a reference and a failed result must not have one");
        }
    }

    static ProcessingResult approved(String providerId, String reference, String message) {
        return new ProcessingResult(providerId, ProcessingOutcome.APPROVED, reference, message);
    }

    static ProcessingResult failed(String providerId, ProcessingOutcome outcome, String message) {
        return new ProcessingResult(providerId, outcome, null, message);
    }

    public boolean isApproved() {
        return outcome == ProcessingOutcome.APPROVED;
    }
}


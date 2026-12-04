package com.paynestsystem.app;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProcessingResult;
import com.paynestsystem.service.RoutedAttempt;
import com.paynestsystem.util.RandFormat;

import java.math.BigDecimal;
import java.time.Instant;

public final class RoutingDemo {

    private static final Instant START = Instant.parse("2026-12-03T08:00:00Z");

    private RoutingDemo() {
    }

    public static void main(String[] args) {
        RoutingSetup setup = RoutingSetup.paynestDefaults(System.out);

        scenario(setup, "1. Low amount: R200,00 to CAPITEC, both providers up",
                new Transaction(new BigDecimal("200.00"), "CAPITEC", START));

        scenario(setup, "2. Unsupported bank: R300,00 to BANK_ZERO",
                new Transaction(new BigDecimal("300.00"), "BANK_ZERO", START.plusSeconds(60)));

        setup.providerA().markDown();
        scenario(setup, "3. Fallback: R200,00 to CAPITEC while PROVIDER_A is down",
                new Transaction(new BigDecimal("200.00"), "CAPITEC", START.plusSeconds(120)));
        setup.providerA().markUp();

        scenario(setup, "4. Tie-break: R2500,00 to FNB (both providers qualify)",
                new Transaction(new BigDecimal("2500.00"), "FNB", START.plusSeconds(180)));

        scenario(setup, "5. High value: R60000,00 to INVESTEC",
                new Transaction(new BigDecimal("60000.00"), "INVESTEC", START.plusSeconds(240)));

        scenario(setup, "6. Fallback by coverage: R20000,00 to TYMEBANK (only PROVIDER_A reaches it)",
                new Transaction(new BigDecimal("20000.00"), "TYMEBANK", START.plusSeconds(300)));

        scenario(setup, "7. Fallback with no taker: R150000,00 to FNB (above every limit)",
                new Transaction(new BigDecimal("150000.00"), "FNB", START.plusSeconds(360)));

        System.out.println();
        System.out.println("=== 8. Velocity: five quick attempts on ABSA, one minute apart ===");
        for (int i = 0; i < 5; i++) {
            RoutedAttempt attempt = setup.service().decide(
                    new Transaction(new BigDecimal("150.00"), "ABSA", START.plusSeconds(600 + 60L * i)));
            System.out.println("    attempt " + (i + 1) + " -> risk " + attempt.risk().level()
                    + " (" + attempt.risk().attemptsInWindow() + " in window)");
        }
    }

    private static void scenario(RoutingSetup setup, String title, Transaction transaction) {
        System.out.println();
        System.out.println("=== " + title + " ===");
        RoutedAttempt attempt = setup.service().decide(transaction);
        System.out.println("    provider : " + attempt.decision().selectedProviderId());
        System.out.println("    fallback : " + attempt.decision().isFallbackUsed());
        System.out.println("    risk     : " + attempt.risk().level() + " " + attempt.risk().reasons());
        attempt.decision().selectedProvider().ifPresent(provider -> {
            ProcessingResult result = provider.process(transaction);
            System.out.println("    call     : " + result.outcome() + " " + (result.isApproved() ? result.reference() : "")
                    + " (" + result.message() + ")");
        });
        if (!attempt.decision().hasProvider()) {
            System.out.println("    no funds move for " + RandFormat.rand(transaction.getAmount()));
        }
    }
}
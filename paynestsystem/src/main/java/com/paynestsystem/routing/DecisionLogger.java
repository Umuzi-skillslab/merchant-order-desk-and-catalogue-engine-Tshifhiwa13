package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.util.RandFormat;

import java.io.PrintStream;
import java.util.Objects;

public class DecisionLogger {

    private final PrintStream out;

    /** Logs to standard output (structured console lines are acceptable for this programme). */
    public DecisionLogger() {
        this(System.out);
    }

    public DecisionLogger(PrintStream out) {
        this.out = Objects.requireNonNull(out, "out is required");
    }

    /**
     * Builds the audit line without printing it.
     *
     * @return one line, with no line breaks
     */
    public String format(Transaction transaction, RiskAssessment risk, RouteDecision decision) {
        String line = "[ROUTE] ts=" + transaction.getTimestamp()
                + " bank=" + transaction.getBank()
                + " amount=" + RandFormat.rand(transaction.getAmount())
                + " risk=" + risk.level()
                + " provider=" + decision.selectedProviderId()
                + " fallback=" + decision.isFallbackUsed()
                + " rules=" + decision.getAppliedRules()
                + " reason=\"" + decision.getReason().replace("\"", "'") + "\"";
        return line.replaceAll("[\\r\\n]+", " ");
    }

    public void log(Transaction transaction, RiskAssessment risk, RouteDecision decision) {
        out.println(format(transaction, risk, decision));
    }
}


package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

/**
 * Evaluates first-pass risk for a transaction before funds move.
 */
public interface RiskEvaluator {

    /**
     * @param transaction the transaction to assess
     * @return the level together with the signals that produced it
     */
    RiskAssessment assess(Transaction transaction);

    /**
     * @param transaction the transaction to assess
     * @return assessed risk level
     */
    default RiskLevel evaluate(Transaction transaction) {
        return assess(transaction).level();
    }
}

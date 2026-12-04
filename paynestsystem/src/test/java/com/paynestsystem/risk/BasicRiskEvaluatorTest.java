package com.paynestsystem.risk;

import com.paynestsystem.config.RiskConfig;
import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks in {@link RiskConfig#paynestDefaults()}: MEDIUM from R10000,00, HIGH from R50000,00;
 * velocity over 10 minutes on the same bank, MEDIUM from the 3rd attempt, HIGH from the 5th.
 */
class BasicRiskEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T08:00:00Z");

    private InMemoryTransactionHistory history;
    private BasicRiskEvaluator evaluator;

    @BeforeEach
    void setUp() {
        history = new InMemoryTransactionHistory();
        evaluator = new BasicRiskEvaluator(RiskConfig.paynestDefaults(), history);
    }

    @Test
    void amountTiersAreInclusiveAtTheirThresholds() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("9999.99", "FNB", NOW)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("10000.00", "FNB", NOW)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("49999.99", "FNB", NOW)));
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("50000.00", "FNB", NOW)));
    }

    @Test
    void thirdAttemptOnTheSameBankInsideTheWindowIsMediumAndFifthIsHigh() {
        assertEquals(RiskLevel.LOW, assessAndRecord(0).level());
        assertEquals(RiskLevel.LOW, assessAndRecord(1).level());
        assertEquals(RiskLevel.MEDIUM, assessAndRecord(2).level());
        assertEquals(RiskLevel.MEDIUM, assessAndRecord(3).level());
        RiskAssessment fifth = assessAndRecord(4);
        assertEquals(RiskLevel.HIGH, fifth.level());
        assertEquals(5, fifth.attemptsInWindow());
    }

    @Test
    void anAttemptExactlyAtTheWindowStartStillCounts() {
        history.record(tx("100.00", "FNB", NOW.minus(Duration.ofMinutes(10))));
        history.record(tx("100.00", "FNB", NOW.minusSeconds(30)));

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB", NOW)));
    }

    @Test
    void anAttemptJustOutsideTheWindowDoesNotCount() {
        history.record(tx("100.00", "FNB", NOW.minus(Duration.ofMinutes(10)).minusMillis(1)));
        history.record(tx("100.00", "FNB", NOW.minusSeconds(30)));

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", NOW)));
    }

    @Test
    void attemptsOnOtherBanksAndLaterAttemptsAreIgnored() {
        history.record(tx("100.00", "ABSA", NOW.minusSeconds(10)));
        history.record(tx("100.00", "ABSA", NOW.minusSeconds(20)));
        history.record(tx("100.00", "FNB", NOW.plusSeconds(10)));

        RiskAssessment assessment = evaluator.assess(tx("100.00", "FNB", NOW));
        assertEquals(1, assessment.attemptsInWindow());
        assertEquals(RiskLevel.LOW, assessment.level());
    }

    @Test
    void overallLevelIsTheHigherOfAmountAndVelocity() {
        history.record(tx("100.00", "FNB", NOW.minusSeconds(60)));
        history.record(tx("100.00", "FNB", NOW.minusSeconds(30)));

        RiskAssessment assessment = evaluator.assess(tx("60000.00", "FNB", NOW));
        assertEquals(RiskLevel.HIGH, assessment.amountLevel());
        assertEquals(RiskLevel.MEDIUM, assessment.velocityLevel());
        assertEquals(RiskLevel.HIGH, assessment.level());
    }

    @Test
    void assessingDoesNotRecordSoItNeverDoubleCounts() {
        evaluator.assess(tx("100.00", "FNB", NOW));
        evaluator.assess(tx("100.00", "FNB", NOW));

        assertEquals(1, evaluator.assess(tx("100.00", "FNB", NOW)).attemptsInWindow());
    }

    @Test
    void reasonsNameTheThresholdsUsed() {
        RiskAssessment assessment = evaluator.assess(tx("12000.00", "FNB", NOW));

        assertEquals(2, assessment.reasons().size());
        assertTrue(assessment.reasons().get(0).contains("amount R12000,00 -> MEDIUM (MEDIUM from R10000,00, HIGH from R50000,00)"));
        assertTrue(assessment.reasons().get(1).contains("1 attempt(s) on FNB in the 10-minute window"));
    }

    @Test
    void changingAThresholdChangesTheLevel() {
        RiskConfig stricter = new RiskConfig(new BigDecimal("1000.00"), new BigDecimal("50000.00"),
                Duration.ofMinutes(10), 3, 5);
        BasicRiskEvaluator strict = new BasicRiskEvaluator(stricter, history);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("2000.00", "FNB", NOW)));
        assertEquals(RiskLevel.MEDIUM, strict.evaluate(tx("2000.00", "FNB", NOW)));
    }

    @Test
    void assessmentLevelMustMatchItsSignals() {
        assertThrows(IllegalArgumentException.class, () -> new RiskAssessment(
                RiskLevel.LOW, RiskLevel.HIGH, RiskLevel.LOW, 1, java.util.List.of()));
    }

    private RiskAssessment assessAndRecord(int minute) {
        Transaction transaction = tx("100.00", "FNB", NOW.plus(Duration.ofMinutes(minute)));
        RiskAssessment assessment = evaluator.assess(transaction);
        history.record(transaction);
        return assessment;
    }

    private static Transaction tx(String amount, String bank, Instant at) {
        return new Transaction(new BigDecimal(amount), bank, at);
    }
}

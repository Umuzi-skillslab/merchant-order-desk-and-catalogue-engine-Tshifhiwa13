package com.paynestsystem.service;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.routing.RouteDecision;

/**
 * Everything decided about one payment attempt before funds move.
 *
 * @param transaction the attempt
 * @param risk        the first-pass risk label and its signals
 * @param decision    the routing decision and its audit trail
 */
public record RoutedAttempt(Transaction transaction, RiskAssessment risk, RouteDecision decision) {
}

package com.paynestsystem.service;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.TransactionHistory;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.routing.RoutingEngine;

import java.util.Objects;


public class PaymentRoutingService {

    private final RoutingEngine engine;
    private final RiskEvaluator riskEvaluator;
    private final TransactionHistory history;
    private final DecisionLogger logger;

    public PaymentRoutingService(RoutingEngine engine, RiskEvaluator riskEvaluator,
                                 TransactionHistory history, DecisionLogger logger) {
        this.engine = Objects.requireNonNull(engine, "engine is required");
        this.riskEvaluator = Objects.requireNonNull(riskEvaluator, "riskEvaluator is required");
        this.history = Objects.requireNonNull(history, "history is required");
        this.logger = Objects.requireNonNull(logger, "logger is required");
    }

    public RoutedAttempt decide(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction is required");
        RiskAssessment risk = riskEvaluator.assess(transaction);
        RouteDecision decision = engine.route(transaction);
        history.record(transaction);
        logger.log(transaction, risk, decision);
        return new RoutedAttempt(transaction, risk, decision);
    }
}

package com.paynestsystem.app;

import com.paynestsystem.config.RiskConfig;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.rules.RuleBook;
import com.paynestsystem.service.PaymentRoutingService;

import java.io.PrintStream;
import java.util.List;

public final class RoutingSetup {

    private final RoutingConfig routingConfig;
    private final ProviderA providerA;
    private final ProviderB providerB;
    private final DefaultRoutingEngine engine;
    private final PaymentRoutingService service;

    private RoutingSetup(RoutingConfig routingConfig, RiskConfig riskConfig, PrintStream logOut) {
        this.routingConfig = routingConfig;
        this.providerA = new ProviderA(routingConfig.supportedBanks(ProviderA.ID), routingConfig.providerLimit(ProviderA.ID));
        this.providerB = new ProviderB(routingConfig.supportedBanks(ProviderB.ID), routingConfig.providerLimit(ProviderB.ID));
        this.engine = new DefaultRoutingEngine(RuleBook.standardRules(routingConfig), List.of(providerA, providerB), routingConfig);
        InMemoryTransactionHistory history = new InMemoryTransactionHistory();
        this.service = new PaymentRoutingService(engine, new BasicRiskEvaluator(riskConfig, history),
                history, new DecisionLogger(logOut));
    }

    /** PayNest's default routing and risk policy, logging to the given stream. */
    public static RoutingSetup paynestDefaults(PrintStream logOut) {
        return new RoutingSetup(RoutingConfig.paynestDefaults(), RiskConfig.paynestDefaults(), logOut);
    }

    /** A custom policy, e.g. a regression test with a changed threshold. */
    public static RoutingSetup with(RoutingConfig routingConfig, RiskConfig riskConfig, PrintStream logOut) {
        return new RoutingSetup(routingConfig, riskConfig, logOut);
    }

    public RoutingConfig routingConfig() {
        return routingConfig;
    }

    public ProviderA providerA() {
        return providerA;
    }

    public ProviderB providerB() {
        return providerB;
    }

    public DefaultRoutingEngine engine() {
        return engine;
    }

    public PaymentRoutingService service() {
        return service;
    }
}


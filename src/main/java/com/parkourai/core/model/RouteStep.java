package com.parkourai.core.model;

public record RouteStep(
    TargetCandidate target,
    StrategyPlan plan,
    String contextKey,
    double cumulativeScore
) {
    public RouteStep {
        if (plan == null) {
            plan = StrategyPlan.baseline();
        }
        if (contextKey == null) {
            contextKey = "";
        }
    }
}

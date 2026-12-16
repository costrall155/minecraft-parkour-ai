package com.parkourai.core.model;

public record AttemptRecord(
    long id,
    String sessionId,
    String contextKey,
    AttemptOutcome outcome,
    FailureReason failureReason,
    String explanation,
    AttemptMetrics metrics,
    StrategyPlan plan,
    int strategyVersion,
    String worldId,
    long timestampMillis
) {
    public AttemptRecord {
        if (sessionId == null) {
            sessionId = "";
        }
        if (contextKey == null) {
            contextKey = "";
        }
        if (outcome == null) {
            outcome = AttemptOutcome.FAILURE;
        }
        if (failureReason == null) {
            failureReason = FailureReason.NONE;
        }
        if (explanation == null) {
            explanation = "";
        }
        if (metrics == null) {
            metrics = new AttemptMetrics(0, 0, 0, 0, 0, true);
        }
        if (plan == null) {
            plan = StrategyPlan.baseline();
        }
        if (worldId == null) {
            worldId = "";
        }
        strategyVersion = Math.max(1, strategyVersion);
    }

    public AttemptRecord withId(long newId) {
        return new AttemptRecord(
            newId, sessionId, contextKey, outcome, failureReason, explanation,
            metrics, plan, strategyVersion, worldId, timestampMillis
        );
    }

    public boolean valid() {
        return outcome != AttemptOutcome.INVALID;
    }
}

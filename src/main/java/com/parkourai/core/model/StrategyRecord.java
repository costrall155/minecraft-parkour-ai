package com.parkourai.core.model;

public record StrategyRecord(
    String contextKey,
    StrategyPlan verifiedPlan,
    StrategyPlan candidatePlan,
    int successes,
    int failures,
    int candidateSuccesses,
    int candidateFailures,
    boolean verified,
    double confidence,
    int version,
    String movementType,
    String lastFailure,
    double bestAccuracy,
    String lastFailedPlanKey,
    long createdAtMillis,
    long updatedAtMillis
) {
    public StrategyRecord {
        if (contextKey == null) {
            contextKey = "";
        }
        if (movementType == null) {
            movementType = "NORMAL_JUMP";
        }
        if (lastFailure == null) {
            lastFailure = "NONE";
        }
        if (lastFailedPlanKey == null) {
            lastFailedPlanKey = "";
        }
        successes = Math.max(0, successes);
        failures = Math.max(0, failures);
        candidateSuccesses = Math.max(0, candidateSuccesses);
        candidateFailures = Math.max(0, candidateFailures);
        confidence = Math.max(0.0, Math.min(1.0, confidence));
        version = Math.max(1, version);
        bestAccuracy = Math.max(0.0, Math.min(1.0, bestAccuracy));
        createdAtMillis = Math.max(0L, createdAtMillis);
        updatedAtMillis = Math.max(0L, updatedAtMillis);
    }

    public static StrategyRecord empty(String contextKey, String movementType) {
        return new StrategyRecord(
            contextKey, null, null, 0, 0, 0, 0, false, 0.0, 1,
            movementType, "NONE", 0.0, "", 0L, 0L
        );
    }

    public StrategyPlan activePlan() {
        if (verifiedPlan != null) {
            return verifiedPlan;
        }
        if (candidatePlan != null) {
            return candidatePlan;
        }
        return StrategyPlan.baseline();
    }

    public StrategyPlan nextPlan() {
        if (candidatePlan != null && !candidatePlan.parameterKey().equals(lastFailedPlanKey)) {
            return candidatePlan;
        }
        if (verifiedPlan != null) {
            return verifiedPlan;
        }
        if (candidatePlan != null) {
            return candidatePlan;
        }
        return StrategyPlan.baseline();
    }

    public int totalAttempts() {
        return successes + failures;
    }

    public double successRate() {
        int total = totalAttempts();
        return total == 0 ? 0.0 : (double) successes / total;
    }

    public double candidateSuccessRate() {
        int total = candidateSuccesses + candidateFailures;
        return total == 0 ? 0.0 : (double) candidateSuccesses / total;
    }
}

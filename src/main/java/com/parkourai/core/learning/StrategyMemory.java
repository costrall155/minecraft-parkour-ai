package com.parkourai.core.learning;

import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.StrategyRecord;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StrategyMemory {
    private static final int VERIFY_MIN_SUCCESSES = 3;
    private static final double VERIFY_MIN_RATE = 0.75;
    private static final int VERIFY_TOTAL_SUCCESSES = 5;
    private static final double VERIFY_TOTAL_RATE = 0.80;

    private final Map<String, StrategyRecord> records = new LinkedHashMap<>();

    public StrategyRecord get(String contextKey) {
        return records.get(contextKey);
    }

    public StrategyPlan selectPlan(String contextKey, MovementProfile profile) {
        StrategyRecord record = records.get(contextKey);
        return record == null ? null : record.nextPlan();
    }

    public StrategyPlan activePlan(String contextKey) {
        StrategyRecord record = records.get(contextKey);
        return record == null ? null : record.nextPlan();
    }

    public StrategyPlan planForContext(ObstacleContext context) {
        StrategyRecord record = records.get(context.key());
        if (record == null) {
            StrategyPlan base = StrategyPlan.baseline(context.movementType());
            return base.withSprint(context.movementType().requiresSprint());
        }
        StrategyPlan plan = record.nextPlan();
        if (plan.movementType() != context.movementType()) {
            plan = plan.withMovementType(context.movementType());
        }
        return plan;
    }

    public StrategyRecord recordSuccess(
        String contextKey,
        StrategyPlan planUsed,
        double landingAccuracy,
        long nowMillis
    ) {
        StrategyPlan safePlan = planUsed == null ? StrategyPlan.baseline() : planUsed;
        StrategyRecord existing = records.get(contextKey);
        if (existing == null) {
            existing = StrategyRecord.empty(contextKey, safePlan.movementType().name());
        }
        long createdAt = existing.createdAtMillis() == 0L ? nowMillis : existing.createdAtMillis();
        double bestAccuracy = Math.max(existing.bestAccuracy(), clampAccuracy(landingAccuracy));

        boolean usedVerified = existing.verifiedPlan() != null
            && existing.verifiedPlan().parameterKey().equals(safePlan.parameterKey());

        int successes = existing.successes() + 1;
        int failures = existing.failures();
        int candidateSuccesses;
        int candidateFailures;
        boolean sameCandidate = existing.candidatePlan() != null
            && existing.candidatePlan().parameterKey().equals(safePlan.parameterKey());
        if (sameCandidate) {
            candidateSuccesses = existing.candidateSuccesses() + 1;
            candidateFailures = existing.candidateFailures();
        } else {
            candidateSuccesses = 1;
            candidateFailures = 0;
        }

        StrategyPlan verifiedPlan = existing.verifiedPlan();
        boolean verified = existing.verified();
        int version = existing.version();
        String lastFailedPlanKey = "";

        double candidateRate = candidateSuccesses + candidateFailures == 0
            ? 0.0
            : (double) candidateSuccesses / (candidateSuccesses + candidateFailures);
        boolean canVerify = candidateSuccesses >= VERIFY_MIN_SUCCESSES && candidateRate >= VERIFY_MIN_RATE;
        double overallRate = successes + failures == 0 ? 0.0 : (double) successes / (successes + failures);
        boolean canVerifyOverall = !verified && successes >= VERIFY_TOTAL_SUCCESSES && overallRate >= VERIFY_TOTAL_RATE;

        if (!usedVerified && (canVerify || canVerifyOverall)) {
            verifiedPlan = safePlan.withVersion(Math.max(existing.version() + 1, safePlan.version()));
            verified = true;
            version = Math.max(existing.version() + 1, safePlan.version());
        }

        double confidence = computeConfidence(successes, failures, verified, candidateSuccesses, candidateFailures);
        StrategyPlan candidatePlan = safePlan.withConfidence(confidence);
        if (verifiedPlan != null) {
            verifiedPlan = verifiedPlan.withConfidence(Math.max(verifiedPlan.confidence(), confidence));
        }

        StrategyRecord updated = new StrategyRecord(
            contextKey,
            verifiedPlan,
            candidatePlan,
            successes,
            failures,
            candidateSuccesses,
            candidateFailures,
            verified,
            confidence,
            version,
            existing.movementType().equals("NORMAL_JUMP") ? safePlan.movementType().name() : existing.movementType(),
            existing.lastFailure(),
            bestAccuracy,
            lastFailedPlanKey,
            createdAt,
            nowMillis
        );
        records.put(contextKey, updated);
        return updated;
    }

    public StrategyRecord recordFailure(
        String contextKey,
        StrategyPlan failedPlan,
        StrategyPlan adjustedPlan,
        FailureReason reason,
        AttemptMetrics metrics,
        long nowMillis
    ) {
        StrategyPlan safeFailed = failedPlan == null ? StrategyPlan.baseline() : failedPlan;
        StrategyPlan safeAdjusted = adjustedPlan == null ? safeFailed : adjustedPlan;
        StrategyRecord existing = records.get(contextKey);
        if (existing == null) {
            existing = StrategyRecord.empty(contextKey, safeFailed.movementType().name());
        }
        long createdAt = existing.createdAtMillis() == 0L ? nowMillis : existing.createdAtMillis();
        int successes = existing.successes();
        int failures = existing.failures() + 1;

        boolean sameCandidate = existing.candidatePlan() != null
            && existing.candidatePlan().parameterKey().equals(safeFailed.parameterKey());
        int candidateSuccesses = sameCandidate ? existing.candidateSuccesses() : 0;
        int candidateFailures = sameCandidate ? existing.candidateFailures() + 1 : 1;

        // A verified plan is never replaced here. The failed attempt becomes a candidate experiment.
        StrategyPlan verifiedPlan = existing.verifiedPlan();
        boolean verified = existing.verified();
        StrategyPlan candidatePlan = safeAdjusted.withVersion(Math.max(existing.version() + 1, safeAdjusted.version()));
        int version = Math.max(existing.version() + 1, safeAdjusted.version());
        double confidence = computeConfidence(successes, failures, verified, candidateSuccesses, candidateFailures);
        String failureName = reason == null ? FailureReason.UNKNOWN.name() : reason.name();

        StrategyRecord updated = new StrategyRecord(
            contextKey,
            verifiedPlan,
            candidatePlan,
            successes,
            failures,
            candidateSuccesses,
            candidateFailures,
            verified,
            confidence,
            version,
            existing.movementType().equals("NORMAL_JUMP") ? safeFailed.movementType().name() : existing.movementType(),
            failureName,
            existing.bestAccuracy(),
            safeFailed.parameterKey(),
            createdAt,
            nowMillis
        );
        records.put(contextKey, updated);
        return updated;
    }

    public void loadFrom(Collection<StrategyRecord> loaded) {
        records.clear();
        if (loaded == null) {
            return;
        }
        for (StrategyRecord record : loaded) {
            if (record != null) {
                records.put(record.contextKey(), record);
            }
        }
    }

    public List<StrategyRecord> all() {
        return new ArrayList<>(records.values());
    }

    public int size() {
        return records.size();
    }

    public int verifiedCount() {
        int count = 0;
        for (StrategyRecord record : records.values()) {
            if (record.verified()) {
                count++;
            }
        }
        return count;
    }

    public String bestStrategy() {
        StrategyRecord best = null;
        double bestScore = -1.0;
        for (StrategyRecord record : records.values()) {
            double score = record.confidence()
                + (record.verified() ? 1.0 : 0.0)
                + record.successRate() * 0.5;
            if (score > bestScore) {
                bestScore = score;
                best = record;
            }
        }
        if (best == null) {
            return "none";
        }
        return best.contextKey() + " -> " + best.nextPlan().describe()
            + String.format(java.util.Locale.ROOT, " (confidence %.2f%s)",
                best.confidence(), best.verified() ? ", verified" : "");
    }

    private static double computeConfidence(
        int successes,
        int failures,
        boolean verified,
        int candidateSuccesses,
        int candidateFailures
    ) {
        double overall = (successes + 1.0) / (successes + failures + 2.0);
        double candidateTotal = candidateSuccesses + candidateFailures;
        double candidate = candidateTotal == 0
            ? overall
            : (candidateSuccesses + 1.0) / (candidateTotal + 2.0);
        double value = verified ? Math.max(overall, candidate * 0.9) : overall * 0.6 + candidate * 0.4;
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static double clampAccuracy(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}

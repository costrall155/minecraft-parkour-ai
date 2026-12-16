package com.parkourai.core.learning;

import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.TrainingSession;
import com.parkourai.core.model.TypeStats;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class StatsAccumulator {
    private int totalAttempts;
    private int successes;
    private int failures;
    private int invalidAttempts;
    private double accuracySum;
    private double ticksSum;
    private final Map<String, TypeStats> byMovementType = new LinkedHashMap<>();
    private final Map<String, TypeStats> byObstacleType = new LinkedHashMap<>();
    private final Map<FailureReason, Integer> failureCounts = new EnumMap<>(FailureReason.class);
    private int verifiedStrategies;
    private int totalStrategies;
    private String bestStrategy = "none";
    private int previousSessionAttempts;
    private int previousSessionSuccesses;

    public static StatsAccumulator from(PerformanceStats stats) {
        StatsAccumulator accumulator = new StatsAccumulator();
        if (stats == null) {
            return accumulator;
        }
        accumulator.totalAttempts = stats.totalAttempts();
        accumulator.successes = stats.successes();
        accumulator.failures = stats.failures();
        accumulator.invalidAttempts = stats.invalidAttempts();
        accumulator.accuracySum = stats.averageLandingAccuracy() * stats.totalAttempts();
        accumulator.ticksSum = stats.averageTicksPerObstacle() * stats.totalAttempts();
        accumulator.byMovementType.putAll(stats.byMovementType());
        accumulator.byObstacleType.putAll(stats.byObstacleType());
        for (Map.Entry<String, Integer> entry : stats.failureCounts().entrySet()) {
            FailureReason reason = FailureReason.fromString(entry.getKey());
            accumulator.failureCounts.put(reason, entry.getValue());
        }
        accumulator.verifiedStrategies = stats.verifiedStrategies();
        accumulator.totalStrategies = stats.totalStrategies();
        accumulator.bestStrategy = stats.bestStrategy();
        accumulator.previousSessionAttempts = stats.previousSessionsAttempts();
        accumulator.previousSessionSuccesses = stats.previousSessionsSuccesses();
        return accumulator;
    }

    public void add(AttemptRecord record) {
        if (record == null) {
            return;
        }
        if (record.outcome() == AttemptOutcome.INVALID) {
            invalidAttempts++;
            return;
        }
        totalAttempts++;
        boolean success = record.outcome() == AttemptOutcome.SUCCESS;
        if (success) {
            successes++;
        } else {
            failures++;
            failureCounts.merge(record.failureReason(), 1, Integer::sum);
        }
        accuracySum += record.metrics().landingAccuracy();
        ticksSum += record.metrics().ticks();
        String movementKey = record.metrics().movementType().name();
        String obstacleKey = movementKey + ":" + record.metrics().direction().name();
        mergeType(byMovementType, movementKey, success, record.metrics().landingAccuracy());
        mergeType(byObstacleType, obstacleKey, success, record.metrics().landingAccuracy());
    }

    public void updateStrategies(StrategyMemory memory) {
        if (memory == null) {
            return;
        }
        verifiedStrategies = memory.verifiedCount();
        totalStrategies = memory.size();
        bestStrategy = memory.bestStrategy();
    }

    public void setPreviousSessions(int attempts, int successes) {
        previousSessionAttempts = Math.max(0, attempts);
        previousSessionSuccesses = Math.max(0, successes);
    }

    public PerformanceStats build(TrainingSession session) {
        TrainingSession safeSession = session == null ? TrainingSession.empty() : session;
        double successRate = totalAttempts == 0 ? 0.0 : (double) successes / totalAttempts;
        double averageAccuracy = totalAttempts == 0 ? 0.0 : accuracySum / totalAttempts;
        double averageTicks = totalAttempts == 0 ? 0.0 : ticksSum / totalAttempts;
        boolean hasImprovement = safeSession.attempts() >= 5 && previousSessionAttempts >= 5;
        double previousRate = previousSessionAttempts == 0
            ? 0.0
            : (double) previousSessionSuccesses / previousSessionAttempts;
        double currentRate = safeSession.successRate();
        double improvement = hasImprovement ? (currentRate - previousRate) * 100.0 : 0.0;
        String mostCommon = mostCommonFailure();
        String summary = String.format(
            Locale.ROOT,
            "Success %.1f%% (%d/%d), verified %d, session %.0fs",
            successRate * 100.0, successes, totalAttempts, verifiedStrategies,
            safeSession.durationSeconds()
        );
        return new PerformanceStats(
            totalAttempts,
            successes,
            failures,
            invalidAttempts,
            successRate,
            byMovementType,
            byObstacleType,
            failureCountMap(),
            averageAccuracy,
            averageTicks,
            bestStrategy,
            mostCommon,
            hasImprovement,
            improvement,
            safeSession.durationSeconds(),
            safeSession.attempts(),
            safeSession.successes(),
            currentRate,
            previousRate,
            previousSessionAttempts,
            previousSessionSuccesses,
            verifiedStrategies,
            totalStrategies,
            summary
        );
    }

    private Map<String, Integer> failureCountMap() {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (Map.Entry<FailureReason, Integer> entry : failureCounts.entrySet()) {
            map.put(entry.getKey().name(), entry.getValue());
        }
        return map;
    }

    private String mostCommonFailure() {
        FailureReason best = null;
        int bestCount = 0;
        for (Map.Entry<FailureReason, Integer> entry : failureCounts.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                best = entry.getKey();
            }
        }
        return best == null ? "none" : best.name();
    }

    private static void mergeType(Map<String, TypeStats> map, String key, boolean success, double accuracy) {
        TypeStats previous = map.getOrDefault(key, TypeStats.empty());
        int attempts = previous.attempts() + 1;
        int successes = previous.successes() + (success ? 1 : 0);
        double averageAccuracy = (previous.averageAccuracy() * previous.attempts() + accuracy) / attempts;
        map.put(key, TypeStats.of(attempts, successes, averageAccuracy));
    }
}

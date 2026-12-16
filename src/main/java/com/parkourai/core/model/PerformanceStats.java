package com.parkourai.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record PerformanceStats(
    int totalAttempts,
    int successes,
    int failures,
    int invalidAttempts,
    double successRate,
    Map<String, TypeStats> byMovementType,
    Map<String, TypeStats> byObstacleType,
    Map<String, Integer> failureCounts,
    double averageLandingAccuracy,
    double averageTicksPerObstacle,
    String bestStrategy,
    String mostCommonFailure,
    boolean hasImprovement,
    double improvementPercent,
    double currentSessionSeconds,
    int currentSessionAttempts,
    int currentSessionSuccesses,
    double currentSessionSuccessRate,
    double previousSessionsSuccessRate,
    int previousSessionsAttempts,
    int previousSessionsSuccesses,
    int verifiedStrategies,
    int totalStrategies,
    String summary
) {
    public PerformanceStats {
        byMovementType = byMovementType == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(byMovementType));
        byObstacleType = byObstacleType == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(byObstacleType));
        failureCounts = failureCounts == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(failureCounts));
        if (bestStrategy == null) {
            bestStrategy = "none";
        }
        if (mostCommonFailure == null) {
            mostCommonFailure = "none";
        }
        if (summary == null) {
            summary = "";
        }
        totalAttempts = Math.max(0, totalAttempts);
        successes = Math.max(0, successes);
        failures = Math.max(0, failures);
        invalidAttempts = Math.max(0, invalidAttempts);
        successRate = clamp(successRate);
        averageLandingAccuracy = clamp(averageLandingAccuracy);
        averageTicksPerObstacle = Math.max(0.0, averageTicksPerObstacle);
        currentSessionSeconds = Math.max(0.0, currentSessionSeconds);
        currentSessionAttempts = Math.max(0, currentSessionAttempts);
        currentSessionSuccesses = Math.max(0, currentSessionSuccesses);
        currentSessionSuccessRate = clamp(currentSessionSuccessRate);
        previousSessionsSuccessRate = clamp(previousSessionsSuccessRate);
        previousSessionsAttempts = Math.max(0, previousSessionsAttempts);
        previousSessionsSuccesses = Math.max(0, previousSessionsSuccesses);
        verifiedStrategies = Math.max(0, verifiedStrategies);
        totalStrategies = Math.max(0, totalStrategies);
    }

    public static PerformanceStats empty() {
        return new PerformanceStats(
            0, 0, 0, 0, 0.0, Map.of(), Map.of(), Map.of(), 0.0, 0.0,
            "none", "none", false, 0.0, 0.0, 0, 0, 0.0, 0.0,
            0, 0, 0, 0, "No attempts recorded yet."
        );
    }

    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        lines.add("Attempts: " + totalAttempts + " | Successes: " + successes
            + " | Failures: " + failures + " | Invalid: " + invalidAttempts);
        lines.add("Overall success rate: " + percent(successRate)
            + " (" + successes + "/" + totalAttempts + ")");
        lines.add("Average landing accuracy: " + percent(averageLandingAccuracy)
            + " | Average time: " + String.format(Locale.ROOT, "%.1f", averageTicksPerObstacle) + " ticks");
        lines.add("Best strategy: " + bestStrategy);
        lines.add("Most common failure: " + mostCommonFailure);
        lines.add("Training duration: " + String.format(Locale.ROOT, "%.1f", currentSessionSeconds) + " s"
            + " | Session rate: " + percent(currentSessionSuccessRate));
        lines.add("Improvement vs previous sessions: "
            + (hasImprovement ? String.format(Locale.ROOT, "%+.1f points", improvementPercent) : "not enough data"));
        lines.add("Verified strategies: " + verifiedStrategies + " | Total strategies: " + totalStrategies);
        lines.add("By movement type:");
        if (byMovementType.isEmpty()) {
            lines.add("  no data");
        } else {
            for (Map.Entry<String, TypeStats> entry : byMovementType.entrySet()) {
                TypeStats value = entry.getValue();
                lines.add("  " + entry.getKey() + ": " + value.successes() + "/" + value.attempts()
                    + " (" + percent(value.successRate()) + "), accuracy " + percent(value.averageAccuracy()));
            }
        }
        lines.add("By obstacle type:");
        if (byObstacleType.isEmpty()) {
            lines.add("  no data");
        } else {
            for (Map.Entry<String, TypeStats> entry : byObstacleType.entrySet()) {
                TypeStats value = entry.getValue();
                lines.add("  " + entry.getKey() + ": " + value.successes() + "/" + value.attempts()
                    + " (" + percent(value.successRate()) + ")");
            }
        }
        return lines;
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value * 100.0);
    }
}

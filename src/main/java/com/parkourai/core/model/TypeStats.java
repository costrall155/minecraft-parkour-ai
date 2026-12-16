package com.parkourai.core.model;

public record TypeStats(
    int attempts,
    int successes,
    double successRate,
    double averageAccuracy
) {
    public TypeStats {
        attempts = Math.max(0, attempts);
        successes = Math.max(0, successes);
        successRate = Math.max(0.0, Math.min(1.0, successRate));
        averageAccuracy = Math.max(0.0, Math.min(1.0, averageAccuracy));
    }

    public static TypeStats empty() {
        return new TypeStats(0, 0, 0.0, 0.0);
    }

    public static TypeStats of(int attempts, int successes, double averageAccuracy) {
        double rate = attempts == 0 ? 0.0 : (double) successes / attempts;
        return new TypeStats(attempts, successes, rate, averageAccuracy);
    }

    public TypeStats merge(TypeStats other) {
        if (other == null || other.attempts == 0) {
            return this;
        }
        if (attempts == 0) {
            return other;
        }
        int combinedAttempts = attempts + other.attempts;
        int combinedSuccesses = successes + other.successes;
        double combinedAccuracy = (averageAccuracy * attempts + other.averageAccuracy * other.attempts) / combinedAttempts;
        return of(combinedAttempts, combinedSuccesses, combinedAccuracy);
    }
}

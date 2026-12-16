package com.parkourai.core.model;

public record TrainingSession(
    String id,
    String courseName,
    String worldId,
    long startedAtMillis,
    long endedAtMillis,
    long elapsedMillis,
    int attempts,
    int successes,
    int failures,
    int invalidAttempts,
    boolean active,
    boolean paused,
    String checkpoint,
    boolean finished,
    int bestStreak,
    int currentStreak,
    int laps,
    long updatedAtMillis
) {
    public TrainingSession {
        if (id == null) {
            id = "";
        }
        if (courseName == null || courseName.isBlank()) {
            courseName = "default";
        }
        if (worldId == null) {
            worldId = "";
        }
        if (checkpoint == null) {
            checkpoint = "";
        }
        startedAtMillis = Math.max(0L, startedAtMillis);
        endedAtMillis = Math.max(0L, endedAtMillis);
        elapsedMillis = Math.max(0L, elapsedMillis);
        attempts = Math.max(0, attempts);
        successes = Math.max(0, successes);
        failures = Math.max(0, failures);
        invalidAttempts = Math.max(0, invalidAttempts);
        bestStreak = Math.max(0, bestStreak);
        currentStreak = Math.max(0, currentStreak);
        laps = Math.max(0, laps);
        updatedAtMillis = Math.max(0L, updatedAtMillis);
    }

    public static TrainingSession empty() {
        return new TrainingSession(
            "", "default", "", 0L, 0L, 0L, 0, 0, 0, 0,
            false, false, "", false, 0, 0, 0, 0L
        );
    }

    public double successRate() {
        return attempts == 0 ? 0.0 : (double) successes / attempts;
    }

    public double durationSeconds() {
        return elapsedMillis / 1000.0;
    }

    public TrainingSession withElapsed(long newElapsedMillis, long nowMillis) {
        return new TrainingSession(
            id, courseName, worldId, startedAtMillis, endedAtMillis, newElapsedMillis,
            attempts, successes, failures, invalidAttempts, active, paused, checkpoint,
            finished, bestStreak, currentStreak, laps, nowMillis
        );
    }

    public TrainingSession withActive(boolean newActive, boolean newPaused, long nowMillis) {
        return new TrainingSession(
            id, courseName, worldId, startedAtMillis, endedAtMillis, elapsedMillis,
            attempts, successes, failures, invalidAttempts, newActive, newPaused, checkpoint,
            finished, bestStreak, currentStreak, laps, nowMillis
        );
    }

    public TrainingSession withEnded(long newEndedAtMillis, long nowMillis) {
        return new TrainingSession(
            id, courseName, worldId, startedAtMillis, newEndedAtMillis, elapsedMillis,
            attempts, successes, failures, invalidAttempts, false, true, checkpoint,
            finished, bestStreak, currentStreak, laps, nowMillis
        );
    }

    public TrainingSession withCounts(
        int newAttempts,
        int newSuccesses,
        int newFailures,
        int newInvalidAttempts,
        int newBestStreak,
        int newCurrentStreak,
        long nowMillis
    ) {
        return new TrainingSession(
            id, courseName, worldId, startedAtMillis, endedAtMillis, elapsedMillis,
            newAttempts, newSuccesses, newFailures, newInvalidAttempts, active, paused, checkpoint,
            finished, newBestStreak, newCurrentStreak, laps, nowMillis
        );
    }

    public TrainingSession withCheckpoint(String newCheckpoint, boolean newFinished, int newLaps, long nowMillis) {
        return new TrainingSession(
            id, courseName, worldId, startedAtMillis, endedAtMillis, elapsedMillis,
            attempts, successes, failures, invalidAttempts, active, paused, newCheckpoint,
            newFinished, bestStreak, currentStreak, newLaps, nowMillis
        );
    }
}

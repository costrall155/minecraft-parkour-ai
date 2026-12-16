package com.parkourai.core.training;

import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.CourseDefinition;
import com.parkourai.core.model.TrainingSession;

import java.util.UUID;
import java.util.function.LongSupplier;

public final class TrainingSessionManager {
    private static final long PERIODIC_SAVE_MILLIS = 5000L;

    private final String worldId;
    private final String courseName;
    private final LongSupplier clockMillis;
    private final SessionStore store;

    private TrainingSession session = TrainingSession.empty();
    private boolean active;
    private boolean paused;
    private long elapsedBase;
    private long resumedAt;
    private long lastSaveAt;

    public TrainingSessionManager(
        String worldId,
        String courseName,
        LongSupplier clockMillis,
        SessionStore store
    ) {
        this.worldId = worldId == null ? "" : worldId;
        this.courseName = courseName == null || courseName.isBlank() ? "default" : courseName;
        this.clockMillis = clockMillis == null ? System::currentTimeMillis : clockMillis;
        this.store = store;
    }

    public boolean restoreFromStore() {
        if (store == null) {
            return false;
        }
        TrainingSession saved = store.loadActiveSession(worldId);
        if (saved == null || !saved.active() || saved.finished()) {
            return false;
        }
        long now = clockMillis.getAsLong();
        session = saved.withActive(true, false, now);
        active = true;
        paused = false;
        elapsedBase = Math.max(0L, saved.elapsedMillis());
        resumedAt = now;
        lastSaveAt = now;
        persist();
        return true;
    }

    public TrainingSession restore(TrainingSession saved) {
        if (saved == null || !saved.active() || saved.finished()) {
            return session;
        }
        long now = clockMillis.getAsLong();
        session = saved.withActive(true, false, now);
        active = true;
        paused = false;
        elapsedBase = Math.max(0L, saved.elapsedMillis());
        resumedAt = now;
        lastSaveAt = now;
        persist();
        return session;
    }

    public TrainingSession start() {
        if (active) {
            return snapshot();
        }
        long now = clockMillis.getAsLong();
        elapsedBase = 0L;
        resumedAt = now;
        lastSaveAt = now;
        active = true;
        paused = false;
        session = new TrainingSession(
            UUID.randomUUID().toString(),
            courseName,
            worldId,
            now,
            0L,
            0L,
            0, 0, 0, 0,
            true,
            false,
            "",
            false,
            0, 0, 0,
            now
        );
        persist();
        return session;
    }

    public void pause() {
        if (!active || paused) {
            return;
        }
        long now = clockMillis.getAsLong();
        elapsedBase = elapsedMillis(now);
        paused = true;
        session = session.withElapsed(elapsedBase, now).withActive(true, true, now);
        lastSaveAt = now;
        persist();
    }

    public void resume() {
        if (!active || !paused) {
            return;
        }
        long now = clockMillis.getAsLong();
        resumedAt = now;
        paused = false;
        session = session.withActive(true, false, now);
        lastSaveAt = now;
        persist();
    }

    public TrainingSession stop() {
        if (!active) {
            return session;
        }
        long now = clockMillis.getAsLong();
        long elapsed = elapsedMillis(now);
        session = session.withElapsed(elapsed, now).withEnded(now, now);
        active = false;
        paused = true;
        elapsedBase = elapsed;
        persist();
        if (store != null) {
            store.clearActiveSession(worldId);
        }
        return session;
    }

    public boolean tick() {
        if (!active || paused) {
            return false;
        }
        long now = clockMillis.getAsLong();
        if (now - lastSaveAt < PERIODIC_SAVE_MILLIS) {
            return false;
        }
        session = session.withElapsed(elapsedMillis(now), now);
        lastSaveAt = now;
        persist();
        return true;
    }

    public TrainingSession recordAttempt(AttemptOutcome outcome, long nowMillis) {
        if (!active || paused) {
            return snapshot();
        }
        AttemptOutcome safeOutcome = outcome == null ? AttemptOutcome.FAILURE : outcome;
        long elapsed = elapsedMillis(nowMillis);
        int attempts = session.attempts();
        int successes = session.successes();
        int failures = session.failures();
        int invalid = session.invalidAttempts();
        int bestStreak = session.bestStreak();
        int currentStreak = session.currentStreak();

        if (safeOutcome == AttemptOutcome.INVALID) {
            invalid++;
        } else if (safeOutcome == AttemptOutcome.SUCCESS) {
            attempts++;
            successes++;
            currentStreak++;
            bestStreak = Math.max(bestStreak, currentStreak);
        } else {
            attempts++;
            failures++;
            currentStreak = 0;
        }

        session = session.withElapsed(elapsed, nowMillis)
            .withCounts(attempts, successes, failures, invalid, bestStreak, currentStreak, nowMillis);
        lastSaveAt = nowMillis;
        persist();
        return session;
    }

    public TrainingSession recordCheckpoint(String checkpoint, long nowMillis) {
        if (!active) {
            return session;
        }
        session = session.withElapsed(elapsedMillis(nowMillis), nowMillis)
            .withCheckpoint(checkpoint == null ? "" : checkpoint, false, session.laps(), nowMillis);
        lastSaveAt = nowMillis;
        persist();
        return session;
    }

    public TrainingSession recordLapFinished(boolean repeat, long nowMillis) {
        if (!active) {
            return session;
        }
        int laps = session.laps() + 1;
        session = session.withElapsed(elapsedMillis(nowMillis), nowMillis)
            .withCheckpoint("", !repeat, laps, nowMillis);
        lastSaveAt = nowMillis;
        persist();
        return session;
    }

    public TrainingSession snapshot() {
        if (!active) {
            return session;
        }
        long now = clockMillis.getAsLong();
        session = session.withElapsed(elapsedMillis(now), now);
        return session;
    }

    public long elapsedMillis(long nowMillis) {
        if (!active) {
            return session.elapsedMillis();
        }
        if (paused) {
            return elapsedBase;
        }
        return elapsedBase + Math.max(0L, nowMillis - resumedAt);
    }

    public double elapsedSeconds() {
        return elapsedMillis(clockMillis.getAsLong()) / 1000.0;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isPaused() {
        return paused;
    }

    public String sessionId() {
        return session.id();
    }

    public TrainingSession current() {
        return snapshot();
    }

    private void persist() {
        if (store != null) {
            store.saveSession(session);
        }
    }
}

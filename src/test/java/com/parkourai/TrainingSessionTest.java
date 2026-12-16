package com.parkourai;

import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.Bounds;
import com.parkourai.core.model.CourseDefinition;
import com.parkourai.core.model.CourseEvent;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.ResetMode;
import com.parkourai.core.model.TrainingSession;
import com.parkourai.core.model.WorldSnapshot;
import com.parkourai.core.training.CourseTracker;
import com.parkourai.core.training.DelayedBlockWaiter;
import com.parkourai.core.training.InMemorySessionStore;
import com.parkourai.core.training.TrainingSessionManager;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingSessionTest {
    @Test
    void startPauseResumeStopSavesContinuously() {
        long[] clock = {1_000L};
        InMemorySessionStore store = new InMemorySessionStore();
        TrainingSessionManager manager = new TrainingSessionManager("local", "test-course", () -> clock[0], store);
        TrainingSession started = manager.start();
        assertThat(started.active()).isTrue();
        assertThat(started.id()).isNotBlank();
        assertThat(manager.isActive()).isTrue();
        assertThat(store.lastSavedActive("local")).isNotNull();

        clock[0] += 6_000L;
        assertThat(manager.tick()).isTrue();
        assertThat(manager.elapsedSeconds()).isEqualTo(6.0);
        assertThat(store.lastSavedActive("local").elapsedMillis()).isEqualTo(6_000L);

        manager.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
        manager.recordAttempt(AttemptOutcome.FAILURE, clock[0]);
        manager.recordAttempt(AttemptOutcome.INVALID, clock[0]);
        TrainingSession counted = manager.current();
        assertThat(counted.attempts()).isEqualTo(2);
        assertThat(counted.successes()).isEqualTo(1);
        assertThat(counted.failures()).isEqualTo(1);
        assertThat(counted.invalidAttempts()).isEqualTo(1);
        assertThat(counted.bestStreak()).isEqualTo(1);

        clock[0] += 4_000L;
        manager.pause();
        assertThat(manager.isPaused()).isTrue();
        assertThat(store.lastSavedActive("local").paused()).isTrue();
        double pausedAt = manager.elapsedSeconds();
        clock[0] += 30_000L;
        assertThat(manager.elapsedSeconds()).isEqualTo(pausedAt);

        manager.resume();
        assertThat(manager.isPaused()).isFalse();
        clock[0] += 2_000L;
        assertThat(manager.elapsedSeconds()).isEqualTo(pausedAt + 2.0);

        TrainingSession stopped = manager.stop();
        assertThat(manager.isActive()).isFalse();
        assertThat(stopped.endedAtMillis()).isGreaterThan(0L);
        assertThat(store.loadActiveSession("local")).isNull();
        assertThat(store.history()).hasSize(1);
        assertThat(store.history().get(0).attempts()).isEqualTo(2);
    }

    @Test
    void recoversActiveSessionAfterRestart() {
        long[] clock = {1_000L};
        InMemorySessionStore store = new InMemorySessionStore();
        TrainingSessionManager first = new TrainingSessionManager("local", "course", () -> clock[0], store);
        String id = first.start().id();
        clock[0] += 5_000L;
        first.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
        first.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
        first.recordAttempt(AttemptOutcome.FAILURE, clock[0]);
        first.pause();

        clock[0] += 60_000L;
        TrainingSessionManager restarted = new TrainingSessionManager("local", "course", () -> clock[0], store);
        assertThat(restarted.restoreFromStore()).isTrue();
        assertThat(restarted.isActive()).isTrue();
        assertThat(restarted.isPaused()).isFalse();
        assertThat(restarted.sessionId()).isEqualTo(id);
        TrainingSession restored = restarted.current();
        assertThat(restored.attempts()).isEqualTo(3);
        assertThat(restored.successes()).isEqualTo(2);
        assertThat(restored.failures()).isEqualTo(1);
        assertThat(restored.elapsedMillis()).isGreaterThanOrEqualTo(5_000L);

        clock[0] += 1_000L;
        restarted.resume();
        restarted.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
        restarted.stop();
        TrainingSessionManager afterStop = new TrainingSessionManager("local", "course", () -> clock[0], store);
        assertThat(afterStop.restoreFromStore()).isFalse();
    }

    @Test
    void checkpointsAndLapsAreRecorded() {
        long[] clock = {1_000L};
        InMemorySessionStore store = new InMemorySessionStore();
        TrainingSessionManager manager = new TrainingSessionManager("local", "course", () -> clock[0], store);
        manager.start();
        manager.recordCheckpoint("checkpoint-1", 2_000L);
        assertThat(manager.current().checkpoint()).isEqualTo("checkpoint-1");

        manager.recordLapFinished(true, 3_000L);
        assertThat(manager.current().laps()).isEqualTo(1);
        assertThat(manager.current().checkpoint()).isBlank();
        assertThat(manager.current().finished()).isFalse();

        manager.recordLapFinished(false, 4_000L);
        assertThat(manager.current().laps()).isEqualTo(2);
        assertThat(manager.current().finished()).isTrue();
    }

    @Test
    void courseTrackerDetectsStartCheckpointsFinishAndBounds() {
        CourseDefinition course = new CourseDefinition(
            "test",
            new Point3(0.0, 1.0, 0.0),
            List.of(new Point3(3.0, 1.0, 0.0), new Point3(6.0, 1.0, 0.0)),
            new Point3(9.0, 1.0, 0.0),
            new Bounds(-2.0, 0.0, -2.0, 12.0, 8.0, 5.0),
            1.0,
            true,
            true,
            ResetMode.NONE,
            ""
        );
        CourseTracker tracker = new CourseTracker(course);
        assertThat(tracker.update(new Point3(20.0, 1.0, 0.0))).isEqualTo(CourseEvent.OUT_OF_BOUNDS);
        assertThat(tracker.update(new Point3(0.4, 1.0, 0.2))).isEqualTo(CourseEvent.START);
        assertThat(tracker.started()).isTrue();
        assertThat(tracker.update(new Point3(3.2, 1.0, 0.0))).isEqualTo(CourseEvent.CHECKPOINT);
        assertThat(tracker.lastCheckpoint()).isEqualTo("checkpoint-1");
        assertThat(tracker.update(new Point3(6.1, 1.0, 0.0))).isEqualTo(CourseEvent.CHECKPOINT);
        assertThat(tracker.lastCheckpoint()).isEqualTo("checkpoint-2");
        assertThat(tracker.update(new Point3(9.0, 1.0, 0.0))).isEqualTo(CourseEvent.FINISH);
        assertThat(tracker.finished()).isTrue();
        assertThat(tracker.update(new Point3(9.0, 1.0, 0.0))).isEqualTo(CourseEvent.NONE);

        tracker.reset();
        assertThat(tracker.started()).isFalse();
        assertThat(tracker.update(new Point3(0.0, 1.0, 0.0))).isEqualTo(CourseEvent.START);
    }

    @Test
    void courseWithoutMarkersNeverFiresEvents() {
        CourseDefinition course = CourseDefinition.empty();
        CourseTracker tracker = new CourseTracker(course);
        assertThat(tracker.update(new Point3(100.0, 64.0, 100.0))).isEqualTo(CourseEvent.NONE);
        assertThat(tracker.started()).isTrue();
        assertThat(tracker.outOfBounds()).isFalse();
    }

    @Test
    void delayedBlockWaiterDetectsLateBlocksAndTimeout() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform delayed = TestFixtures.block(0, 4, 2, 2);
        WorldSnapshot without = TestFixtures.world(start);
        WorldSnapshot with = TestFixtures.world(start, delayed);

        DelayedBlockWaiter waiter = new DelayedBlockWaiter(20);
        waiter.begin(delayed.id());
        assertThat(waiter.isWaiting()).isTrue();
        assertThat(waiter.targetPresent(without)).isFalse();
        assertThat(waiter.targetPresent(with)).isTrue();
        for (int i = 0; i < 21; i++) {
            waiter.tick();
        }
        assertThat(waiter.timedOut()).isTrue();
        waiter.reset();
        assertThat(waiter.isWaiting()).isFalse();
        assertThat(waiter.waitedTicks()).isZero();
    }
}

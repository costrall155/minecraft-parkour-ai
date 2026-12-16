package com.parkourai;

import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.StrategyRecord;
import com.parkourai.core.model.TrainingSession;
import com.parkourai.core.training.SessionStore;
import com.parkourai.core.training.TrainingSessionManager;
import com.parkourai.storage.DatabaseService;
import com.parkourai.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

class SqliteStoreTest {
    @TempDir
    Path tempDir;

    private static AttemptRecord attempt(String contextKey, AttemptOutcome outcome, FailureReason reason, long ts) {
        MovementType type = MovementType.SPRINT_JUMP;
        AttemptMetrics metrics = new AttemptMetrics(
            2.0, 0.0, 1.5, 0.8, 0.3, 12, true, type, Direction8.AHEAD,
            0.2, 0.1, 1.4, 0.0, reason
        );
        return new AttemptRecord(
            0L, "sess-1", contextKey, outcome, reason, "test explanation",
            metrics, StrategyPlan.baseline(type).withSprint(true), 1, "local", ts
        );
    }

    private static StrategyRecord strategy(
        String contextKey,
        StrategyPlan verified,
        StrategyPlan candidate,
        int successes,
        int failures,
        int candidateSuccesses,
        int candidateFailures,
        boolean verifiedFlag,
        long updated
    ) {
        return new StrategyRecord(
            contextKey, verified, candidate, successes, failures,
            candidateSuccesses, candidateFailures, verifiedFlag, 0.75, 2,
            "SPRINT_JUMP", failures > 0 ? "FELL_SHORT" : "NONE", 0.9, "",
            1000L, updated
        );
    }

    @Test
    void savesAndLoadsAttemptsStrategiesAndStats() throws Exception {
        Path file = tempDir.resolve("parkour.db");
        StrategyPlan attemptPlan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true).withTakeoffTicks(1);
        String contextKey = "g4:h0:dAHEAD:l2:mSPRINT_JUMP:s0:t0:r2";
        try (SqliteStore store = new SqliteStore(file)) {
            store.saveAttemptAndStrategy(
                attempt(contextKey, AttemptOutcome.SUCCESS, FailureReason.NONE, 2000L),
                strategy(contextKey, null, plan, 1, 0, 1, 0, false, 2000L),
                TrainingSession.empty()
            );
            List<AttemptRecord> attempts = store.loadAllAttempts();
            assertThat(attempts).hasSize(1);
            AttemptRecord loaded = attempts.get(0);
            assertThat(loaded.outcome()).isEqualTo(AttemptOutcome.SUCCESS);
            assertThat(loaded.metrics().gap()).isEqualTo(2.0);
            assertThat(loaded.metrics().movementType()).isEqualTo(MovementType.SPRINT_JUMP);
            assertThat(loaded.plan().parameterKey()).isEqualTo(attemptPlan.parameterKey());
            assertThat(loaded.timestampMillis()).isEqualTo(2000L);

            List<StrategyRecord> strategies = store.loadAllStrategies();
            assertThat(strategies).hasSize(1);
            StrategyRecord loadedStrategy = strategies.get(0);
            assertThat(loadedStrategy.candidatePlan().parameterKey()).isEqualTo(plan.parameterKey());
            assertThat(loadedStrategy.successes()).isEqualTo(1);
            assertThat(loadedStrategy.verified()).isFalse();
            assertThat(store.loadPlan(contextKey).parameterKey()).isEqualTo(plan.parameterKey());

            PerformanceStats stats = store.loadStats();
            assertThat(stats.totalAttempts()).isEqualTo(1);
            assertThat(stats.successes()).isEqualTo(1);
            assertThat(stats.successRate()).isEqualTo(1.0);
            assertThat(stats.byMovementType()).containsKey("SPRINT_JUMP");
            assertThat(stats.byObstacleType()).containsKey("SPRINT_JUMP:AHEAD");
        }
    }

    @Test
    void verifiedPlanSurvivesFailedExperimentsAndCleanup() throws Exception {
        Path file = tempDir.resolve("verified.db");
        String key = "verified-context";
        String otherKey = "empty-context";
        StrategyPlan verifiedPlan = StrategyPlan.baseline(MovementType.SPRINT_JUMP)
            .withSprint(true).withTakeoffTicks(2).withVersion(2);
        StrategyPlan experiment = verifiedPlan.withTakeoffTicks(-1);
        try (SqliteStore store = new SqliteStore(file)) {
            store.saveAttemptAndStrategy(
                attempt(key, AttemptOutcome.SUCCESS, FailureReason.NONE, 1000L),
                strategy(key, verifiedPlan, verifiedPlan, 3, 0, 3, 0, true, 1000L),
                null
            );
            store.saveAttemptAndStrategy(
                attempt(key, AttemptOutcome.FAILURE, FailureReason.FELL_SHORT, 2000L),
                strategy(key, verifiedPlan, experiment, 3, 1, 0, 1, true, 2000L),
                null
            );
            StrategyRecord loaded = store.loadAllStrategies().get(0);
            assertThat(loaded.verified()).isTrue();
            assertThat(loaded.verifiedPlan().parameterKey()).isEqualTo(verifiedPlan.parameterKey());
            assertThat(loaded.candidatePlan().parameterKey()).isEqualTo(experiment.parameterKey());
            assertThat(store.loadPlan(key).parameterKey()).isEqualTo(verifiedPlan.parameterKey());

            StrategyRecord empty = strategy(otherKey, null, StrategyPlan.baseline(),
                0, 0, 0, 0, false, 3000L);
            store.saveAttemptAndStrategy(
                attempt(otherKey, AttemptOutcome.FAILURE, FailureReason.TIMEOUT, 3000L),
                empty,
                null
            );
            assertThat(store.loadAllStrategies()).hasSize(2);
            int removed = store.cleanupUnverified();
            assertThat(removed).isEqualTo(1);
            assertThat(store.countVerifiedStrategies()).isEqualTo(1);
            assertThat(store.loadAllStrategies()).hasSize(1);
            assertThat(store.loadAllStrategies().get(0).contextKey()).isEqualTo(key);
            assertThat(store.loadPlan(key).parameterKey()).isEqualTo(verifiedPlan.parameterKey());
        }
    }

    @Test
    void migratesOriginalPrototypeTablesWithoutLosingRows() throws Exception {
        Path file = tempDir.resolve("old.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE attempts (id INTEGER PRIMARY KEY AUTOINCREMENT, context_key TEXT NOT NULL, outcome TEXT NOT NULL, gap REAL, height_delta REAL, landing_distance REAL, plan TEXT, created_at TEXT)");
            statement.execute("CREATE TABLE strategies (context_key TEXT PRIMARY KEY, plan TEXT, successes INTEGER, failures INTEGER, verified INTEGER, confidence REAL, updated_at TEXT)");
            statement.execute("INSERT INTO attempts(context_key,outcome,gap,height_delta,landing_distance,plan,created_at) VALUES('old','SUCCESS',1.0,0.0,0.5,'0,false,0,0.0','2026-01-01T00:00:00Z')");
            statement.execute("INSERT INTO strategies(context_key,plan,successes,failures,verified,confidence,updated_at) VALUES('old','0,false,0,0.0',3,0,1,0.8,'2026-01-01T00:00:00Z')");
        }
        try (SqliteStore store = new SqliteStore(file)) {
            List<StrategyRecord> strategies = store.loadAllStrategies();
            assertThat(strategies).hasSize(1);
            StrategyRecord loaded = strategies.get(0);
            assertThat(loaded.contextKey()).isEqualTo("old");
            assertThat(loaded.verified()).isTrue();
            assertThat(loaded.verifiedPlan()).isNotNull();
            assertThat(loaded.candidatePlan()).isNotNull();
            assertThat(loaded.successes()).isEqualTo(3);

            List<AttemptRecord> attempts = store.loadAllAttempts();
            assertThat(attempts).hasSize(1);
            assertThat(attempts.get(0).outcome()).isEqualTo(AttemptOutcome.SUCCESS);

            PerformanceStats stats = store.loadStats();
            assertThat(stats.successes()).isEqualTo(1);
            assertThat(stats.verifiedStrategies()).isEqualTo(1);
        }
    }

    @Test
    void backupRestoreAndPruneKeepDataSafe() throws Exception {
        Path file = tempDir.resolve("backup.db");
        Path backupDir = tempDir.resolve("backups");
        try (SqliteStore store = new SqliteStore(file)) {
            store.saveAttemptAndStrategy(
                attempt("ctx-1", AttemptOutcome.SUCCESS, FailureReason.NONE, 1000L),
                strategy("ctx-1", null, StrategyPlan.baseline(), 1, 0, 1, 0, false, 1000L),
                null
            );
            Path firstBackup = store.backup(backupDir);
            assertThat(Files.isRegularFile(firstBackup)).isTrue();
            assertThat(SqliteStore.listBackups(backupDir)).hasSize(1);

            store.saveAttemptAndStrategy(
                attempt("ctx-2", AttemptOutcome.SUCCESS, FailureReason.NONE, 2000L),
                null,
                null
            );
            assertThat(store.countAttempts()).isEqualTo(2);

            store.restoreFrom(firstBackup);
            assertThat(store.countAttempts()).isEqualTo(1);
            assertThat(store.loadAllAttempts().get(0).contextKey()).isEqualTo("ctx-1");
            assertThat(store.loadAllStrategies()).hasSize(1);

            store.saveAttemptAndStrategy(
                attempt("ctx-3", AttemptOutcome.SUCCESS, FailureReason.NONE, 3000L),
                null,
                null
            );
            Thread.sleep(10L);
            Path secondBackup = store.backup(backupDir);
            assertThat(SqliteStore.listBackups(backupDir)).hasSize(2);
            SqliteStore.pruneBackups(backupDir, 1);
            assertThat(SqliteStore.listBackups(backupDir)).hasSize(1);
            assertThat(SqliteStore.listBackups(backupDir)).containsExactly(secondBackup);
        }
        try (SqliteStore reopened = new SqliteStore(file)) {
            assertThat(reopened.countAttempts()).isEqualTo(2);
        }
    }

    @Test
    void recoversInterruptedTrainingSessionFromDatabase() throws Exception {
        Path file = tempDir.resolve("sessions.db");
        long[] clock = {1_000L};
        String sessionId;
        try (SqliteStore store = new SqliteStore(file)) {
            SessionStore adapter = new SessionStore() {
                @Override
                public void saveSession(TrainingSession session) {
                    try {
                        store.saveSession(session);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }

                @Override
                public TrainingSession loadActiveSession(String worldId) {
                    try {
                        return store.loadActiveSession(worldId);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }

                @Override
                public void clearActiveSession(String worldId) {
                    // stop() persists active=false.
                }
            };
            TrainingSessionManager manager = new TrainingSessionManager("local", "course", () -> clock[0], adapter);
            sessionId = manager.start().id();
            clock[0] += 5_000L;
            manager.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
            manager.recordAttempt(AttemptOutcome.FAILURE, clock[0]);
            manager.pause();
        }

        clock[0] += 100_000L;
        try (SqliteStore store = new SqliteStore(file)) {
            SessionStore adapter = new SessionStore() {
                @Override
                public void saveSession(TrainingSession session) {
                    try {
                        store.saveSession(session);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }

                @Override
                public TrainingSession loadActiveSession(String worldId) {
                    try {
                        return store.loadActiveSession(worldId);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }

                @Override
                public void clearActiveSession(String worldId) {
                    // stop() persists active=false.
                }
            };
            TrainingSessionManager manager = new TrainingSessionManager("local", "course", () -> clock[0], adapter);
            assertThat(store.loadMostRecentActiveSession()).isNotNull();
            assertThat(store.loadMostRecentActiveSession().id()).isEqualTo(sessionId);
            assertThat(manager.restoreFromStore()).isTrue();
            assertThat(manager.sessionId()).isEqualTo(sessionId);
            assertThat(manager.current().attempts()).isEqualTo(2);
            assertThat(manager.current().successes()).isEqualTo(1);
            clock[0] += 1_000L;
            manager.resume();
            manager.recordAttempt(AttemptOutcome.SUCCESS, clock[0]);
            manager.stop();
            assertThat(store.loadActiveSession("local")).isNull();
            assertThat(store.loadSessions()).hasSize(1);
            assertThat(store.loadSessions().get(0).attempts()).isEqualTo(3);
        }
    }

    @Test
    void longTrainingKeepsEveryAttempt() throws Exception {
        Path file = tempDir.resolve("long.db");
        try (SqliteStore store = new SqliteStore(file)) {
            for (int i = 0; i < 180; i++) {
                AttemptOutcome outcome = i % 2 == 0 ? AttemptOutcome.SUCCESS : AttemptOutcome.FAILURE;
                FailureReason reason = outcome == AttemptOutcome.SUCCESS ? FailureReason.NONE : FailureReason.FELL_SHORT;
                store.saveAttemptAndStrategy(
                    attempt("ctx-long", outcome, reason, 1000L + i * 100L),
                    null,
                    null
                );
            }
            assertThat(store.countAttempts()).isEqualTo(180);
            PerformanceStats stats = store.loadStats();
            assertThat(stats.totalAttempts()).isEqualTo(180);
            assertThat(stats.successes()).isEqualTo(90);
            assertThat(stats.failures()).isEqualTo(90);
            assertThat(stats.mostCommonFailure()).isEqualTo("FELL_SHORT");
            assertThat(store.loadRecentAttempts(10)).hasSize(10);
        }
        try (SqliteStore reopened = new SqliteStore(file)) {
            assertThat(reopened.countAttempts()).isEqualTo(180);
            assertThat(reopened.loadAllAttempts()).hasSize(180);
        }
    }

    @Test
    void databaseServiceLoadsAndWritesInBackground() throws Exception {
        Path file = tempDir.resolve("service.db");
        Path backupDir = tempDir.resolve("service-backups");
        DatabaseService service = new DatabaseService(file, backupDir);
        try {
            service.start();
            waitFor(() -> service.isReady() || service.failed(), 10_000L);
            assertThat(service.failed()).isFalse();
            assertThat(service.isReady()).isTrue();
            assertThat(service.loadedVersion()).isGreaterThanOrEqualTo(1L);

            service.submitAttempt(
                attempt("ctx-service", AttemptOutcome.SUCCESS, FailureReason.NONE, 4000L),
                strategy("ctx-service", null, StrategyPlan.baseline(), 1, 0, 1, 0, false, 4000L),
                null
            );
            service.requestBackup();
            waitFor(() -> !SqliteStore.listBackups(backupDir).isEmpty(), 10_000L);
            assertThat(SqliteStore.listBackups(backupDir)).isNotEmpty();
            assertThat(service.status()).contains("Backup saved");
        } finally {
            service.close();
        }
        try (SqliteStore reopened = new SqliteStore(file)) {
            assertThat(reopened.countAttempts()).isEqualTo(1);
        }
    }

    private static void waitFor(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L);
        }
    }
}

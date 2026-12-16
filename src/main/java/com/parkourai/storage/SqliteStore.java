package com.parkourai.storage;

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
import com.parkourai.core.model.TypeStats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

public final class SqliteStore implements AutoCloseable {
    private static final DateTimeFormatter BACKUP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT);
    private static final int SCHEMA_VERSION = 2;

    private final Path file;
    private final boolean memory;
    private Connection connection;

    public SqliteStore(Path file) throws SQLException, IOException {
        if (file == null) {
            throw new IllegalArgumentException("Database path is required.");
        }
        this.memory = ":memory:".equals(file.toString());
        this.file = memory ? file : file.toAbsolutePath();
        if (!memory) {
            Path parent = this.file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        }
        open();
    }

    private void open() throws SQLException, IOException {
        String url = memory ? "jdbc:sqlite::memory:" : "jdbc:sqlite:" + file;
        connection = DriverManager.getConnection(url);
        configure();
        migrate();
    }

    private void configure() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout=5000");
            statement.execute("PRAGMA foreign_keys=ON");
            if (!memory) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA synchronous=NORMAL");
            }
        }
    }

    private void migrate() throws SQLException {
        int version = readUserVersion();
        if (version >= SCHEMA_VERSION) {
            return;
        }
        connection.setAutoCommit(false);
        try {
            if (version < 1) {
                migrationV1();
            }
            if (version < 2) {
                migrationV2();
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA user_version=" + SCHEMA_VERSION);
            }
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private int readUserVersion() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }

    private void migrationV1() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE IF NOT EXISTS attempts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    session_id TEXT NOT NULL DEFAULT '',
                    context_key TEXT NOT NULL,
                    outcome TEXT NOT NULL,
                    failure_reason TEXT NOT NULL DEFAULT 'NONE',
                    explanation TEXT NOT NULL DEFAULT '',
                    gap REAL NOT NULL DEFAULT 0,
                    height_delta REAL NOT NULL DEFAULT 0,
                    landing_distance REAL NOT NULL DEFAULT 0,
                    landing_accuracy REAL NOT NULL DEFAULT 0,
                    takeoff_speed REAL NOT NULL DEFAULT 0,
                    ticks INTEGER NOT NULL DEFAULT 0,
                    clean INTEGER NOT NULL DEFAULT 1,
                    movement_type TEXT NOT NULL DEFAULT 'NORMAL_JUMP',
                    direction TEXT NOT NULL DEFAULT 'AHEAD',
                    overshoot REAL NOT NULL DEFAULT 0,
                    shortfall REAL NOT NULL DEFAULT 0,
                    max_height REAL NOT NULL DEFAULT 0,
                    plan TEXT NOT NULL DEFAULT '',
                    strategy_version INTEGER NOT NULL DEFAULT 1,
                    world_id TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL DEFAULT ''
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS strategies (
                    context_key TEXT PRIMARY KEY,
                    verified_plan TEXT,
                    candidate_plan TEXT,
                    plan TEXT NOT NULL DEFAULT '',
                    successes INTEGER NOT NULL DEFAULT 0,
                    failures INTEGER NOT NULL DEFAULT 0,
                    candidate_successes INTEGER NOT NULL DEFAULT 0,
                    candidate_failures INTEGER NOT NULL DEFAULT 0,
                    verified INTEGER NOT NULL DEFAULT 0,
                    confidence REAL NOT NULL DEFAULT 0,
                    version INTEGER NOT NULL DEFAULT 1,
                    movement_type TEXT NOT NULL DEFAULT 'NORMAL_JUMP',
                    last_failure TEXT NOT NULL DEFAULT 'NONE',
                    best_accuracy REAL NOT NULL DEFAULT 0,
                    last_failed_plan_key TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL DEFAULT 0,
                    updated_at_ms INTEGER NOT NULL DEFAULT 0,
                    updated_at TEXT NOT NULL DEFAULT ''
                )
                """);
            statement.execute("""
                CREATE TABLE IF NOT EXISTS sessions (
                    id TEXT PRIMARY KEY,
                    course_name TEXT NOT NULL DEFAULT 'default',
                    world_id TEXT NOT NULL DEFAULT '',
                    started_at_ms INTEGER NOT NULL DEFAULT 0,
                    ended_at_ms INTEGER NOT NULL DEFAULT 0,
                    elapsed_ms INTEGER NOT NULL DEFAULT 0,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    successes INTEGER NOT NULL DEFAULT 0,
                    failures INTEGER NOT NULL DEFAULT 0,
                    invalid_attempts INTEGER NOT NULL DEFAULT 0,
                    active INTEGER NOT NULL DEFAULT 1,
                    paused INTEGER NOT NULL DEFAULT 0,
                    checkpoint TEXT NOT NULL DEFAULT '',
                    finished INTEGER NOT NULL DEFAULT 0,
                    best_streak INTEGER NOT NULL DEFAULT 0,
                    current_streak INTEGER NOT NULL DEFAULT 0,
                    laps INTEGER NOT NULL DEFAULT 0,
                    updated_at_ms INTEGER NOT NULL DEFAULT 0
                )
                """);
        }

        // Upgrade the original prototype tables without losing old rows.
        ensureColumn("attempts", "session_id", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("attempts", "failure_reason", "TEXT NOT NULL DEFAULT 'NONE'");
        ensureColumn("attempts", "explanation", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("attempts", "landing_accuracy", "REAL NOT NULL DEFAULT 0");
        ensureColumn("attempts", "takeoff_speed", "REAL NOT NULL DEFAULT 0");
        ensureColumn("attempts", "ticks", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("attempts", "clean", "INTEGER NOT NULL DEFAULT 1");
        ensureColumn("attempts", "movement_type", "TEXT NOT NULL DEFAULT 'NORMAL_JUMP'");
        ensureColumn("attempts", "direction", "TEXT NOT NULL DEFAULT 'AHEAD'");
        ensureColumn("attempts", "overshoot", "REAL NOT NULL DEFAULT 0");
        ensureColumn("attempts", "shortfall", "REAL NOT NULL DEFAULT 0");
        ensureColumn("attempts", "max_height", "REAL NOT NULL DEFAULT 0");
        ensureColumn("attempts", "plan", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("attempts", "strategy_version", "INTEGER NOT NULL DEFAULT 1");
        ensureColumn("attempts", "world_id", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("attempts", "created_at_ms", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("attempts", "created_at", "TEXT NOT NULL DEFAULT ''");

        ensureColumn("strategies", "verified_plan", "TEXT");
        ensureColumn("strategies", "candidate_plan", "TEXT");
        ensureColumn("strategies", "plan", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("strategies", "candidate_successes", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("strategies", "candidate_failures", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("strategies", "confidence", "REAL NOT NULL DEFAULT 0");
        ensureColumn("strategies", "version", "INTEGER NOT NULL DEFAULT 1");
        ensureColumn("strategies", "movement_type", "TEXT NOT NULL DEFAULT 'NORMAL_JUMP'");
        ensureColumn("strategies", "last_failure", "TEXT NOT NULL DEFAULT 'NONE'");
        ensureColumn("strategies", "best_accuracy", "REAL NOT NULL DEFAULT 0");
        ensureColumn("strategies", "last_failed_plan_key", "TEXT NOT NULL DEFAULT ''");
        ensureColumn("strategies", "created_at_ms", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("strategies", "updated_at_ms", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("strategies", "updated_at", "TEXT NOT NULL DEFAULT ''");

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                UPDATE strategies
                SET candidate_plan = plan
                WHERE (candidate_plan IS NULL OR candidate_plan = '')
                  AND plan IS NOT NULL AND plan <> ''
                """);
            statement.executeUpdate("""
                UPDATE strategies
                SET verified_plan = plan
                WHERE verified = 1
                  AND (verified_plan IS NULL OR verified_plan = '')
                  AND plan IS NOT NULL AND plan <> ''
                """);
            statement.executeUpdate("""
                UPDATE attempts
                SET created_at_ms = CAST(strftime('%s', created_at) AS INTEGER) * 1000
                WHERE created_at_ms = 0 AND created_at <> ''
                """);
            statement.executeUpdate("""
                UPDATE strategies
                SET updated_at_ms = CAST(strftime('%s', updated_at) AS INTEGER) * 1000
                WHERE updated_at_ms = 0 AND updated_at <> ''
                """);
        }
    }

    private void migrationV2() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_context ON attempts(context_key)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_session ON attempts(session_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_created ON attempts(created_at_ms)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_active ON sessions(active, updated_at_ms)");
        }
    }

    private void ensureColumn(String table, String column, String definition) throws SQLException {
        if (columnExists(table, column)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private boolean columnExists(String table, String column) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (result.next()) {
                if (column.equalsIgnoreCase(result.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    public synchronized void saveAttemptAndStrategy(
        AttemptRecord attempt,
        StrategyRecord strategy,
        TrainingSession session
    ) throws SQLException {
        connection.setAutoCommit(false);
        try {
            insertAttempt(attempt);
            upsertStrategy(strategy);
            if (session != null) {
                upsertSession(session);
            }
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void insertAttempt(AttemptRecord attempt) throws SQLException {
        long timestamp = attempt.timestampMillis() > 0 ? attempt.timestampMillis() : System.currentTimeMillis();
        AttemptMetrics metrics = attempt.metrics();
        String sql = """
            INSERT INTO attempts(
                session_id, context_key, outcome, failure_reason, explanation,
                gap, height_delta, landing_distance, landing_accuracy, takeoff_speed,
                ticks, clean, movement_type, direction, overshoot, shortfall, max_height,
                plan, strategy_version, world_id, created_at_ms, created_at
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, attempt.sessionId());
            statement.setString(2, attempt.contextKey());
            statement.setString(3, attempt.outcome().name());
            statement.setString(4, attempt.failureReason().name());
            statement.setString(5, attempt.explanation());
            statement.setDouble(6, metrics.gap());
            statement.setDouble(7, metrics.heightDelta());
            statement.setDouble(8, metrics.landingDistance());
            statement.setDouble(9, metrics.landingAccuracy());
            statement.setDouble(10, metrics.takeoffSpeed());
            statement.setInt(11, metrics.ticks());
            statement.setInt(12, metrics.clean() ? 1 : 0);
            statement.setString(13, metrics.movementType().name());
            statement.setString(14, metrics.direction().name());
            statement.setDouble(15, metrics.overshoot());
            statement.setDouble(16, metrics.shortfall());
            statement.setDouble(17, metrics.maxHeight());
            statement.setString(18, attempt.plan().encode());
            statement.setInt(19, attempt.strategyVersion());
            statement.setString(20, attempt.worldId());
            statement.setLong(21, timestamp);
            statement.setString(22, Instant.ofEpochMilli(timestamp).toString());
            statement.executeUpdate();
        }
    }

    private void upsertStrategy(StrategyRecord strategy) throws SQLException {
        if (strategy == null) {
            return;
        }
        long timestamp = strategy.updatedAtMillis() > 0 ? strategy.updatedAtMillis() : System.currentTimeMillis();
        long created = strategy.createdAtMillis() > 0 ? strategy.createdAtMillis() : timestamp;
        StrategyPlan activePlan = strategy.verifiedPlan() != null ? strategy.verifiedPlan() : strategy.candidatePlan();
        String sql = """
            INSERT INTO strategies(
                context_key, verified_plan, candidate_plan, plan, successes, failures,
                candidate_successes, candidate_failures, verified, confidence, version,
                movement_type, last_failure, best_accuracy, last_failed_plan_key,
                created_at_ms, updated_at_ms, updated_at
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(context_key) DO UPDATE SET
                verified_plan = CASE
                    WHEN excluded.verified = 1 AND excluded.verified_plan IS NOT NULL
                        THEN excluded.verified_plan
                    ELSE COALESCE(strategies.verified_plan, excluded.verified_plan)
                END,
                candidate_plan = excluded.candidate_plan,
                plan = excluded.plan,
                successes = excluded.successes,
                failures = excluded.failures,
                candidate_successes = excluded.candidate_successes,
                candidate_failures = excluded.candidate_failures,
                verified = CASE WHEN strategies.verified = 1 OR excluded.verified = 1 THEN 1 ELSE 0 END,
                confidence = excluded.confidence,
                version = MAX(strategies.version, excluded.version),
                movement_type = excluded.movement_type,
                last_failure = excluded.last_failure,
                best_accuracy = MAX(strategies.best_accuracy, excluded.best_accuracy),
                last_failed_plan_key = excluded.last_failed_plan_key,
                created_at_ms = CASE WHEN strategies.created_at_ms > 0 THEN strategies.created_at_ms ELSE excluded.created_at_ms END,
                updated_at_ms = excluded.updated_at_ms,
                updated_at = excluded.updated_at
            """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, strategy.contextKey());
            statement.setString(2, strategy.verifiedPlan() == null ? null : strategy.verifiedPlan().encode());
            statement.setString(3, strategy.candidatePlan() == null ? null : strategy.candidatePlan().encode());
            statement.setString(4, activePlan == null ? "" : activePlan.encode());
            statement.setInt(5, strategy.successes());
            statement.setInt(6, strategy.failures());
            statement.setInt(7, strategy.candidateSuccesses());
            statement.setInt(8, strategy.candidateFailures());
            statement.setInt(9, strategy.verified() ? 1 : 0);
            statement.setDouble(10, strategy.confidence());
            statement.setInt(11, strategy.version());
            statement.setString(12, strategy.movementType());
            statement.setString(13, strategy.lastFailure());
            statement.setDouble(14, strategy.bestAccuracy());
            statement.setString(15, strategy.lastFailedPlanKey());
            statement.setLong(16, created);
            statement.setLong(17, timestamp);
            statement.setString(18, Instant.ofEpochMilli(timestamp).toString());
            statement.executeUpdate();
        }
    }

    public synchronized void saveSession(TrainingSession session) throws SQLException {
        if (session == null) {
            return;
        }
        upsertSession(session);
    }

    private void upsertSession(TrainingSession session) throws SQLException {
        String sql = """
            INSERT INTO sessions(
                id, course_name, world_id, started_at_ms, ended_at_ms, elapsed_ms,
                attempts, successes, failures, invalid_attempts, active, paused,
                checkpoint, finished, best_streak, current_streak, laps, updated_at_ms
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
                course_name = excluded.course_name,
                world_id = excluded.world_id,
                started_at_ms = excluded.started_at_ms,
                ended_at_ms = excluded.ended_at_ms,
                elapsed_ms = excluded.elapsed_ms,
                attempts = excluded.attempts,
                successes = excluded.successes,
                failures = excluded.failures,
                invalid_attempts = excluded.invalid_attempts,
                active = excluded.active,
                paused = excluded.paused,
                checkpoint = excluded.checkpoint,
                finished = excluded.finished,
                best_streak = excluded.best_streak,
                current_streak = excluded.current_streak,
                laps = excluded.laps,
                updated_at_ms = excluded.updated_at_ms
            """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, session.id());
            statement.setString(2, session.courseName());
            statement.setString(3, session.worldId());
            statement.setLong(4, session.startedAtMillis());
            statement.setLong(5, session.endedAtMillis());
            statement.setLong(6, session.elapsedMillis());
            statement.setInt(7, session.attempts());
            statement.setInt(8, session.successes());
            statement.setInt(9, session.failures());
            statement.setInt(10, session.invalidAttempts());
            statement.setInt(11, session.active() ? 1 : 0);
            statement.setInt(12, session.paused() ? 1 : 0);
            statement.setString(13, session.checkpoint());
            statement.setInt(14, session.finished() ? 1 : 0);
            statement.setInt(15, session.bestStreak());
            statement.setInt(16, session.currentStreak());
            statement.setInt(17, session.laps());
            statement.setLong(18, session.updatedAtMillis());
            statement.executeUpdate();
        }
    }

    public synchronized StrategyPlan loadPlan(String contextKey) throws SQLException {
        String sql = "SELECT verified_plan, candidate_plan, plan, verified FROM strategies WHERE context_key=?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, contextKey);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return StrategyPlan.baseline();
                }
                String verified = result.getString(1);
                String candidate = result.getString(2);
                String legacy = result.getString(3);
                if (verified != null && !verified.isBlank()) {
                    return StrategyPlan.decode(verified);
                }
                if (candidate != null && !candidate.isBlank()) {
                    return StrategyPlan.decode(candidate);
                }
                if (legacy != null && !legacy.isBlank()) {
                    return StrategyPlan.decode(legacy);
                }
                return StrategyPlan.baseline();
            }
        }
    }

    public synchronized List<StrategyRecord> loadAllStrategies() throws SQLException {
        List<StrategyRecord> strategies = new ArrayList<>();
        String sql = """
            SELECT context_key, verified_plan, candidate_plan, plan, successes, failures,
                   candidate_successes, candidate_failures, verified, confidence, version,
                   movement_type, last_failure, best_accuracy, last_failed_plan_key,
                   created_at_ms, updated_at_ms
            FROM strategies
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                String contextKey = result.getString("context_key");
                StrategyPlan verifiedPlan = decodeNullable(result.getString("verified_plan"));
                StrategyPlan candidatePlan = decodeNullable(result.getString("candidate_plan"));
                String legacy = result.getString("plan");
                boolean verified = result.getInt("verified") == 1;
                if (verifiedPlan == null && verified && legacy != null && !legacy.isBlank()) {
                    verifiedPlan = StrategyPlan.decode(legacy);
                }
                if (candidatePlan == null && legacy != null && !legacy.isBlank()) {
                    candidatePlan = StrategyPlan.decode(legacy);
                }
                if (candidatePlan == null && verifiedPlan == null) {
                    candidatePlan = StrategyPlan.baseline();
                }
                StrategyPlan active = verifiedPlan != null ? verifiedPlan : candidatePlan;
                String movementType = result.getString("movement_type");
                if ((movementType == null || movementType.isBlank() || "NORMAL_JUMP".equals(movementType))
                    && active != null) {
                    movementType = active.movementType().name();
                }
                long updated = result.getLong("updated_at_ms");
                long created = result.getLong("created_at_ms");
                strategies.add(new StrategyRecord(
                    contextKey,
                    verifiedPlan,
                    candidatePlan,
                    result.getInt("successes"),
                    result.getInt("failures"),
                    result.getInt("candidate_successes"),
                    result.getInt("candidate_failures"),
                    verified,
                    result.getDouble("confidence"),
                    result.getInt("version"),
                    movementType,
                    result.getString("last_failure"),
                    result.getDouble("best_accuracy"),
                    result.getString("last_failed_plan_key"),
                    created,
                    updated
                ));
            }
        }
        return strategies;
    }

    public synchronized TrainingSession loadMostRecentActiveSession() throws SQLException {
        String sql = "SELECT * FROM sessions WHERE active=1 ORDER BY updated_at_ms DESC LIMIT 1";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            return result.next() ? readSession(result) : null;
        }
    }

    public synchronized TrainingSession loadActiveSession(String worldId) throws SQLException {
        String sql = "SELECT * FROM sessions WHERE active=1 ORDER BY updated_at_ms DESC LIMIT 1";
        if (worldId != null && !worldId.isBlank()) {
            sql = "SELECT * FROM sessions WHERE active=1 AND world_id=? ORDER BY updated_at_ms DESC LIMIT 1";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (worldId != null && !worldId.isBlank()) {
                statement.setString(1, worldId);
            }
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readSession(result) : null;
            }
        }
    }

    public synchronized List<TrainingSession> loadSessions() throws SQLException {
        List<TrainingSession> sessions = new ArrayList<>();
        String sql = "SELECT * FROM sessions ORDER BY started_at_ms ASC";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                sessions.add(readSession(result));
            }
        }
        return sessions;
    }

    private TrainingSession readSession(ResultSet result) throws SQLException {
        return new TrainingSession(
            result.getString("id"),
            result.getString("course_name"),
            result.getString("world_id"),
            result.getLong("started_at_ms"),
            result.getLong("ended_at_ms"),
            result.getLong("elapsed_ms"),
            result.getInt("attempts"),
            result.getInt("successes"),
            result.getInt("failures"),
            result.getInt("invalid_attempts"),
            result.getInt("active") == 1,
            result.getInt("paused") == 1,
            result.getString("checkpoint"),
            result.getInt("finished") == 1,
            result.getInt("best_streak"),
            result.getInt("current_streak"),
            result.getInt("laps"),
            result.getLong("updated_at_ms")
        );
    }

    public synchronized List<AttemptRecord> loadRecentAttempts(int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(10000, limit));
        List<AttemptRecord> attempts = new ArrayList<>();
        String sql = "SELECT * FROM attempts ORDER BY id DESC LIMIT ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, safeLimit);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    attempts.add(readAttempt(result));
                }
            }
        }
        attempts.sort(Comparator.comparingLong(AttemptRecord::id));
        return attempts;
    }

    public synchronized List<AttemptRecord> loadAllAttempts() throws SQLException {
        List<AttemptRecord> attempts = new ArrayList<>();
        String sql = "SELECT * FROM attempts ORDER BY id ASC";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                attempts.add(readAttempt(result));
            }
        }
        return attempts;
    }

    private AttemptRecord readAttempt(ResultSet result) throws SQLException {
        MovementType movementType;
        try {
            movementType = MovementType.valueOf(result.getString("movement_type"));
        } catch (RuntimeException ex) {
            movementType = MovementType.NORMAL_JUMP;
        }
        Direction8 direction;
        try {
            direction = Direction8.valueOf(result.getString("direction"));
        } catch (RuntimeException ex) {
            direction = Direction8.AHEAD;
        }
        AttemptMetrics metrics = new AttemptMetrics(
            result.getDouble("gap"),
            result.getDouble("height_delta"),
            result.getDouble("landing_distance"),
            result.getDouble("landing_accuracy"),
            result.getDouble("takeoff_speed"),
            result.getInt("ticks"),
            result.getInt("clean") == 1,
            movementType,
            direction,
            result.getDouble("overshoot"),
            result.getDouble("shortfall"),
            result.getDouble("max_height"),
            0.0,
            FailureReason.fromString(result.getString("failure_reason"))
        );
        return new AttemptRecord(
            result.getLong("id"),
            result.getString("session_id"),
            result.getString("context_key"),
            AttemptOutcome.fromString(result.getString("outcome")),
            FailureReason.fromString(result.getString("failure_reason")),
            result.getString("explanation"),
            metrics,
            StrategyPlan.decode(result.getString("plan")),
            result.getInt("strategy_version"),
            result.getString("world_id"),
            result.getLong("created_at_ms")
        );
    }

    public synchronized PerformanceStats loadStats() throws SQLException {
        int successes = 0;
        int failures = 0;
        int invalid = 0;
        double averageAccuracy = 0.0;
        double averageTicks = 0.0;
        String totalsSql = """
            SELECT
                COALESCE(SUM(CASE WHEN outcome='SUCCESS' THEN 1 ELSE 0 END),0),
                COALESCE(SUM(CASE WHEN outcome='FAILURE' THEN 1 ELSE 0 END),0),
                COALESCE(SUM(CASE WHEN outcome='INVALID' THEN 1 ELSE 0 END),0),
                COALESCE(AVG(CASE WHEN outcome IN ('SUCCESS','FAILURE') THEN landing_accuracy END),0),
                COALESCE(AVG(CASE WHEN outcome IN ('SUCCESS','FAILURE') THEN ticks END),0)
            FROM attempts
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(totalsSql)) {
            if (result.next()) {
                successes = result.getInt(1);
                failures = result.getInt(2);
                invalid = result.getInt(3);
                averageAccuracy = result.getDouble(4);
                averageTicks = result.getDouble(5);
            }
        }
        int total = successes + failures;
        double successRate = total == 0 ? 0.0 : (double) successes / total;

        Map<String, TypeStats> byMovement = new LinkedHashMap<>();
        String movementSql = """
            SELECT movement_type, COUNT(*),
                   SUM(CASE WHEN outcome='SUCCESS' THEN 1 ELSE 0 END),
                   AVG(landing_accuracy)
            FROM attempts
            WHERE outcome IN ('SUCCESS','FAILURE')
            GROUP BY movement_type
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(movementSql)) {
            while (result.next()) {
                byMovement.put(result.getString(1), TypeStats.of(
                    result.getInt(2), result.getInt(3), result.getDouble(4)
                ));
            }
        }

        Map<String, TypeStats> byObstacle = new LinkedHashMap<>();
        String obstacleSql = """
            SELECT movement_type || ':' || direction, COUNT(*),
                   SUM(CASE WHEN outcome='SUCCESS' THEN 1 ELSE 0 END),
                   AVG(landing_accuracy)
            FROM attempts
            WHERE outcome IN ('SUCCESS','FAILURE')
            GROUP BY movement_type, direction
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(obstacleSql)) {
            while (result.next()) {
                byObstacle.put(result.getString(1), TypeStats.of(
                    result.getInt(2), result.getInt(3), result.getDouble(4)
                ));
            }
        }

        Map<String, Integer> failureCounts = new LinkedHashMap<>();
        String failureSql = """
            SELECT failure_reason, COUNT(*)
            FROM attempts
            WHERE outcome='FAILURE'
            GROUP BY failure_reason
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(failureSql)) {
            while (result.next()) {
                failureCounts.put(result.getString(1), result.getInt(2));
            }
        }
        String mostCommonFailure = "none";
        int maxFailureCount = 0;
        for (Map.Entry<String, Integer> entry : failureCounts.entrySet()) {
            if (entry.getValue() > maxFailureCount) {
                maxFailureCount = entry.getValue();
                mostCommonFailure = entry.getKey();
            }
        }

        int verified = 0;
        int totalStrategies = 0;
        String strategySql = "SELECT COUNT(*), COALESCE(SUM(CASE WHEN verified=1 THEN 1 ELSE 0 END),0) FROM strategies";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(strategySql)) {
            if (result.next()) {
                totalStrategies = result.getInt(1);
                verified = result.getInt(2);
            }
        }

        String bestStrategy = "none";
        String bestSql = """
            SELECT context_key, verified_plan, candidate_plan, plan, confidence, verified
            FROM strategies
            ORDER BY verified DESC, confidence DESC, successes DESC
            LIMIT 1
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(bestSql)) {
            if (result.next()) {
                StrategyPlan plan = decodeNullable(result.getString("verified_plan"));
                if (plan == null) {
                    plan = decodeNullable(result.getString("candidate_plan"));
                }
                if (plan == null) {
                    plan = decodeNullable(result.getString("plan"));
                }
                if (plan == null) {
                    plan = StrategyPlan.baseline();
                }
                bestStrategy = result.getString("context_key") + " -> " + plan.describe()
                    + String.format(Locale.ROOT, " (confidence %.2f%s)",
                        result.getDouble("confidence"),
                        result.getInt("verified") == 1 ? ", verified" : "");
            }
        }

        int previousAttempts = 0;
        int previousSuccesses = 0;
        String previousSql = """
            SELECT COALESCE(SUM(attempts),0), COALESCE(SUM(successes),0)
            FROM sessions
            WHERE active=0 AND attempts>=5
            """;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(previousSql)) {
            if (result.next()) {
                previousAttempts = result.getInt(1);
                previousSuccesses = result.getInt(2);
            }
        }
        double previousRate = previousAttempts == 0 ? 0.0 : (double) previousSuccesses / previousAttempts;
        String summary = String.format(
            Locale.ROOT,
            "Success %.1f%% (%d/%d), verified %d",
            successRate * 100.0, successes, total, verified
        );
        return new PerformanceStats(
            total,
            successes,
            failures,
            invalid,
            successRate,
            byMovement,
            byObstacle,
            failureCounts,
            averageAccuracy,
            averageTicks,
            bestStrategy,
            mostCommonFailure,
            false,
            0.0,
            0.0,
            0,
            0,
            0.0,
            previousRate,
            previousAttempts,
            previousSuccesses,
            verified,
            totalStrategies,
            summary
        );
    }

    public synchronized Path backup(Path directory) throws SQLException, IOException {
        if (directory == null) {
            throw new IOException("Backup directory is required.");
        }
        Files.createDirectories(directory);
        String baseName = "parkour-" + LocalDateTime.now().format(BACKUP_FORMAT);
        Path target = directory.resolve(baseName + ".db").toAbsolutePath();
        int suffix = 1;
        while (Files.exists(target)) {
            target = directory.resolve(baseName + "-" + suffix + ".db").toAbsolutePath();
            suffix++;
        }
        String escaped = target.toString().replace("'", "''");
        try (Statement statement = connection.createStatement()) {
            statement.execute("VACUUM INTO '" + escaped + "'");
        }
        return target;
    }

    public static List<Path> listBackups(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".db"))
                .sorted(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed())
                .toList();
        } catch (IOException ex) {
            return List.of();
        }
    }

    public static void pruneBackups(Path directory, int keep) {
        List<Path> backups = listBackups(directory);
        int safeKeep = Math.max(1, keep);
        for (int i = safeKeep; i < backups.size(); i++) {
            try {
                Files.deleteIfExists(backups.get(i));
            } catch (IOException ex) {
                // Ignore old backup cleanup failures.
            }
        }
    }

    public synchronized void restoreFrom(Path backup) throws SQLException, IOException {
        if (memory) {
            throw new IOException("Cannot restore a file backup into an in-memory database.");
        }
        if (backup == null || !Files.isRegularFile(backup)) {
            throw new IOException("Backup file not found.");
        }
        if (!hasSqliteHeader(backup)) {
            throw new IOException("Backup file is not a valid SQLite database.");
        }
        close();
        try {
            Files.deleteIfExists(Path.of(file + "-wal"));
            Files.deleteIfExists(Path.of(file + "-shm"));
            Files.copy(backup, file, StandardCopyOption.REPLACE_EXISTING);
            open();
        } catch (SQLException | IOException ex) {
            try {
                open();
            } catch (SQLException | IOException ignored) {
                // Keep the original restore failure.
            }
            throw ex;
        }
    }

    private static boolean hasSqliteHeader(Path path) throws IOException {
        byte[] header = new byte[16];
        try (var input = Files.newInputStream(path)) {
            int read = input.read(header);
            if (read < 16) {
                return false;
            }
        }
        return new String(header, StandardCharsets.US_ASCII).equals("SQLite format 3\u0000");
    }

    public synchronized int cleanupUnverified() throws SQLException {
        // Verified strategies are never deleted by cleanup.
        String sql = "DELETE FROM strategies WHERE verified=0 AND successes=0 AND candidate_successes=0";
        try (Statement statement = connection.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    public synchronized int countAttempts() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM attempts")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }

    public synchronized int countVerifiedStrategies() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM strategies WHERE verified=1")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }

    public Path databasePath() {
        return file;
    }

    public boolean isMemory() {
        return memory;
    }

    private static StrategyPlan decodeNullable(String value) {
        return value == null || value.isBlank() ? null : StrategyPlan.decode(value);
    }

    @Override
    public synchronized void close() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }
}

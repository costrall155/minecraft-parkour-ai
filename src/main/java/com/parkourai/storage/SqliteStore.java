package com.parkourai.storage;

import com.parkourai.core.model.*;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;

public final class SqliteStore implements AutoCloseable {
    private final Connection connection;

    public SqliteStore(Path file) throws SQLException, IOException {
        Files.createDirectories(file.getParent());
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("CREATE TABLE IF NOT EXISTS attempts(id INTEGER PRIMARY KEY, context_key TEXT NOT NULL, outcome TEXT NOT NULL, explanation TEXT NOT NULL, gap REAL NOT NULL, height_delta REAL NOT NULL, landing_distance REAL NOT NULL, created_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS strategies(context_key TEXT PRIMARY KEY, plan TEXT NOT NULL, successes INTEGER NOT NULL DEFAULT 0, failures INTEGER NOT NULL DEFAULT 0, verified INTEGER NOT NULL DEFAULT 0, updated_at TEXT NOT NULL)");
        }
    }

    public synchronized void saveAttempt(String context, String outcome, String explanation, AttemptMetrics m, StrategyPlan plan) throws SQLException {
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement p = connection.prepareStatement("INSERT INTO attempts(context_key,outcome,explanation,gap,height_delta,landing_distance,created_at) VALUES(?,?,?,?,?,?,?)")) {
                p.setString(1, context); p.setString(2, outcome); p.setString(3, explanation);
                p.setDouble(4, m.gap()); p.setDouble(5, m.heightDelta()); p.setDouble(6, m.landingDistance());
                p.setString(7, Instant.now().toString()); p.executeUpdate();
            }
            try (PreparedStatement p = connection.prepareStatement("INSERT INTO strategies(context_key,plan,successes,failures,verified,updated_at) VALUES(?,?,?, ?,0,?) ON CONFLICT(context_key) DO UPDATE SET plan=excluded.plan, successes=strategies.successes+excluded.successes, failures=strategies.failures+excluded.failures, verified=CASE WHEN strategies.verified=1 THEN 1 ELSE 0 END, updated_at=excluded.updated_at")) {
                p.setString(1, context); p.setString(2, plan.encode());
                p.setInt(3, "SUCCESS".equals(outcome) ? 1 : 0); p.setInt(4, "SUCCESS".equals(outcome) ? 0 : 1);
                p.setString(5, Instant.now().toString()); p.executeUpdate();
            }
            try (Statement s = connection.createStatement()) { s.executeUpdate("UPDATE strategies SET verified=1 WHERE context_key=" + quote(context) + " AND successes>=5 AND successes*1.0/(successes+failures)>=0.8"); }
            connection.commit();
        } catch (SQLException ex) { connection.rollback(); throw ex; }
        finally { connection.setAutoCommit(true); }
    }

    public synchronized StrategyPlan loadPlan(String context) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement("SELECT plan FROM strategies WHERE context_key=?")) {
            p.setString(1, context);
            try (ResultSet r = p.executeQuery()) { return r.next() ? StrategyPlan.decode(r.getString(1)) : StrategyPlan.baseline(); }
        }
    }

    public synchronized String stats() throws SQLException {
        try (Statement s = connection.createStatement(); ResultSet r = s.executeQuery("SELECT COUNT(*), SUM(CASE WHEN outcome='SUCCESS' THEN 1 ELSE 0 END), COUNT(DISTINCT context_key) FROM attempts")) {
            if (!r.next()) return "No attempts recorded";
            int total = r.getInt(1), wins = r.getInt(2);
            return "Attempts: " + total + " | Successes: " + wins + " | Rate: " + (total == 0 ? 0 : Math.round(wins * 100.0 / total)) + "% | Contexts: " + r.getInt(3);
        }
    }

    public synchronized void backup(Path directory) throws IOException, SQLException {
        Files.createDirectories(directory);
        try (Statement s = connection.createStatement()) { s.execute("PRAGMA wal_checkpoint(FULL)"); }
        Files.copy(Path.of(connection.getMetaData().getURL().substring("jdbc:sqlite:".length())),
            directory.resolve("parkour-" + System.currentTimeMillis() + ".db"), StandardCopyOption.COPY_ATTRIBUTES);
    }

    private static String quote(String value) { return "'" + value.replace("'", "''") + "'"; }
    @Override public synchronized void close() throws SQLException { connection.close(); }
}

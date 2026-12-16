package com.parkourai.storage;

import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.StrategyRecord;
import com.parkourai.core.model.TrainingSession;
import com.parkourai.core.training.SessionStore;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class DatabaseService implements AutoCloseable {
    public record LoadedData(
        List<StrategyRecord> strategies,
        TrainingSession activeSession,
        PerformanceStats stats,
        long loadedAtMillis
    ) {
    }

    private final ExecutorService executor;
    private final Path databasePath;
    private final Path backupDirectory;
    private final SessionStore sessionStore;
    private volatile SqliteStore store;
    private volatile LoadedData loaded = new LoadedData(List.of(), null, PerformanceStats.empty(), 0L);
    private volatile long loadedVersion;
    private volatile String status = "Database starting";
    private volatile boolean ready;
    private volatile boolean failed;
    private volatile int maxBackups = 10;

    public DatabaseService(Path databasePath, Path backupDirectory) {
        this.databasePath = databasePath;
        this.backupDirectory = backupDirectory;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "parkour-ai-db");
            thread.setDaemon(true);
            return thread;
        });
        this.sessionStore = new SessionStore() {
            @Override
            public void saveSession(TrainingSession session) {
                submitSession(session);
            }

            @Override
            public TrainingSession loadActiveSession(String worldId) {
                LoadedData data = loaded;
                if (data == null || data.activeSession() == null) {
                    return null;
                }
                if (worldId == null || worldId.isBlank() || data.activeSession().worldId().equals(worldId)) {
                    return data.activeSession();
                }
                return null;
            }

            @Override
            public void clearActiveSession(String worldId) {
                // The session row is persisted with active=false by stop().
            }
        };
    }

    public void start() {
        executor.execute(() -> {
            try {
                store = new SqliteStore(databasePath);
                reloadInternal();
                ready = true;
                status = "Database ready: " + databasePath.getFileName();
            } catch (Exception ex) {
                failed = true;
                status = "Database unavailable: " + shortMessage(ex);
            }
        });
    }

    private void reloadInternal() throws Exception {
        SqliteStore current = store;
        if (current == null) {
            return;
        }
        LoadedData data = new LoadedData(
            current.loadAllStrategies(),
            current.loadMostRecentActiveSession(),
            current.loadStats(),
            System.currentTimeMillis()
        );
        loaded = data;
        loadedVersion++;
    }

    public SessionStore sessionStore() {
        return sessionStore;
    }

    public boolean isReady() {
        return ready;
    }

    public boolean failed() {
        return failed;
    }

    public String status() {
        return status;
    }

    public LoadedData loaded() {
        return loaded;
    }

    public long loadedVersion() {
        return loadedVersion;
    }

    public void setMaxBackups(int maxBackups) {
        this.maxBackups = Math.max(1, maxBackups);
    }

    public void submitAttempt(AttemptRecord attempt, StrategyRecord strategy, TrainingSession session) {
        executor.execute(() -> {
            try {
                SqliteStore current = store;
                if (current == null) {
                    status = "Database not ready; attempt kept in memory only";
                    return;
                }
                current.saveAttemptAndStrategy(attempt, strategy, session);
            } catch (Exception ex) {
                status = "Database write failed: " + shortMessage(ex);
            }
        });
    }

    public void submitSession(TrainingSession session) {
        executor.execute(() -> {
            try {
                SqliteStore current = store;
                if (current != null) {
                    current.saveSession(session);
                }
            } catch (Exception ex) {
                status = "Session save failed: " + shortMessage(ex);
            }
        });
    }

    public void requestBackup() {
        executor.execute(() -> {
            try {
                SqliteStore current = store;
                if (current == null) {
                    status = "Backup failed: database not ready";
                    return;
                }
                Path backup = current.backup(backupDirectory);
                SqliteStore.pruneBackups(backupDirectory, maxBackups);
                status = "Backup saved: " + backup.getFileName();
            } catch (Exception ex) {
                status = "Backup failed: " + shortMessage(ex);
            }
        });
    }

    public void requestRestoreLatest() {
        executor.execute(() -> {
            try {
                SqliteStore current = store;
                if (current == null) {
                    status = "Restore failed: database not ready";
                    return;
                }
                List<Path> backups = SqliteStore.listBackups(backupDirectory);
                if (backups.isEmpty()) {
                    status = "Restore failed: no backups found";
                    return;
                }
                Path latest = backups.get(0);
                current.restoreFrom(latest);
                reloadInternal();
                status = "Restored backup: " + latest.getFileName();
            } catch (Exception ex) {
                status = "Restore failed: " + shortMessage(ex);
            }
        });
    }

    public void requestCleanupUnverified() {
        executor.execute(() -> {
            try {
                SqliteStore current = store;
                if (current == null) {
                    status = "Cleanup failed: database not ready";
                    return;
                }
                int removed = current.cleanupUnverified();
                reloadInternal();
                status = "Removed " + removed + " unverified strategies; verified strategies kept";
            } catch (Exception ex) {
                status = "Cleanup failed: " + shortMessage(ex);
            }
        });
    }

    public void requestReload() {
        executor.execute(() -> {
            try {
                reloadInternal();
            } catch (Exception ex) {
                status = "Reload failed: " + shortMessage(ex);
            }
        });
    }

    private static String shortMessage(Exception ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? ex.getClass().getSimpleName() : message;
    }

    @Override
    public void close() {
        try {
            executor.submit(() -> {
                SqliteStore current = store;
                if (current != null) {
                    try {
                        current.close();
                    } catch (Exception ignored) {
                        // Closing during shutdown must not throw.
                    }
                }
            }).get(3, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // Best-effort shutdown flush.
        } finally {
            executor.shutdownNow();
        }
    }
}

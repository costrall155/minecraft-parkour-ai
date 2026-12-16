package com.parkourai.core.learning;

import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.TrainingSession;

import java.util.List;

public final class PerformanceAnalyzer {
    public PerformanceStats analyze(
        List<AttemptRecord> attempts,
        List<TrainingSession> sessions,
        StrategyMemory memory,
        TrainingSession currentSession,
        long nowMillis
    ) {
        StatsAccumulator accumulator = new StatsAccumulator();
        TrainingSession safeCurrent = currentSession == null ? TrainingSession.empty() : currentSession;
        int previousAttempts = 0;
        int previousSuccesses = 0;
        if (sessions != null) {
            for (TrainingSession session : sessions) {
                if (session == null || session.id().equals(safeCurrent.id())) {
                    continue;
                }
                if (session.attempts() >= 5) {
                    previousAttempts += session.attempts();
                    previousSuccesses += session.successes();
                }
            }
        }
        accumulator.setPreviousSessions(previousAttempts, previousSuccesses);
        if (attempts != null) {
            for (AttemptRecord attempt : attempts) {
                accumulator.add(attempt);
            }
        }
        accumulator.updateStrategies(memory);
        return accumulator.build(safeCurrent);
    }
}

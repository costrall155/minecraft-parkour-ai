package com.parkourai;

import com.parkourai.core.learning.PerformanceAnalyzer;
import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TrainingSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PerformanceAnalyzerTest {
    private final PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

    private static AttemptRecord record(
        AttemptOutcome outcome,
        FailureReason reason,
        MovementType type,
        Direction8 direction,
        double accuracy,
        int ticks,
        double shortfall,
        double overshoot
    ) {
        AttemptMetrics metrics = new AttemptMetrics(
            2.0, 0.0, shortfall > 0 ? 0.5 : 0.1, accuracy, 0.3, ticks, true,
            type, direction, overshoot, shortfall, 1.4, 0.0, reason
        );
        return new AttemptRecord(
            0L, "session", "ctx", outcome, reason, "explanation", metrics,
            StrategyPlan.baseline(type), 1, "local", 1000L
        );
    }

    private static TrainingSession session(String id, int attempts, int successes) {
        return new TrainingSession(
            id, "course", "local", 0L, 10_000L, 10_000L,
            attempts, successes, attempts - successes, 0,
            false, false, "", false, 0, 0, 0, 10_000L
        );
    }

    @Test
    void emptyDataProducesZeroStatsWithoutFabricatedNumbers() {
        PerformanceStats stats = analyzer.analyze(
            List.of(), List.of(), new StrategyMemory(), TrainingSession.empty(), 1000L
        );
        assertThat(stats.totalAttempts()).isZero();
        assertThat(stats.successes()).isZero();
        assertThat(stats.failures()).isZero();
        assertThat(stats.successRate()).isZero();
        assertThat(stats.averageLandingAccuracy()).isZero();
        assertThat(stats.averageTicksPerObstacle()).isZero();
        assertThat(stats.bestStrategy()).isEqualTo("none");
        assertThat(stats.mostCommonFailure()).isEqualTo("none");
        assertThat(stats.hasImprovement()).isFalse();
        assertThat(stats.improvementPercent()).isZero();
        assertThat(stats.verifiedStrategies()).isZero();
        assertThat(stats.totalStrategies()).isZero();
    }

    @Test
    void aggregatesRealAttemptsByTypeObstacleAndFailure() {
        List<AttemptRecord> attempts = new ArrayList<>();
        attempts.add(record(AttemptOutcome.SUCCESS, FailureReason.NONE, MovementType.SPRINT_JUMP, Direction8.AHEAD, 0.9, 20, 0.0, 0.0));
        attempts.add(record(AttemptOutcome.SUCCESS, FailureReason.NONE, MovementType.SPRINT_JUMP, Direction8.AHEAD, 0.7, 22, 0.0, 0.0));
        attempts.add(record(AttemptOutcome.FAILURE, FailureReason.FELL_SHORT, MovementType.SPRINT_JUMP, Direction8.AHEAD, 0.0, 18, 0.5, 0.0));
        attempts.add(record(AttemptOutcome.FAILURE, FailureReason.FELL_SHORT, MovementType.NARROW_LANDING, Direction8.LEFT, 0.0, 16, 0.3, 0.0));
        attempts.add(record(AttemptOutcome.FAILURE, FailureReason.OVERSHOT, MovementType.SHORT_JUMP, Direction8.AHEAD, 0.0, 14, 0.0, 0.4));
        attempts.add(record(AttemptOutcome.INVALID, FailureReason.TELEPORTED, MovementType.SPRINT_JUMP, Direction8.AHEAD, 0.0, 0, 0.0, 0.0));

        PerformanceStats stats = analyzer.analyze(
            attempts, List.of(), new StrategyMemory(), TrainingSession.empty(), 1000L
        );
        assertThat(stats.totalAttempts()).isEqualTo(5);
        assertThat(stats.successes()).isEqualTo(2);
        assertThat(stats.failures()).isEqualTo(3);
        assertThat(stats.invalidAttempts()).isEqualTo(1);
        assertThat(stats.successRate()).isEqualTo(0.4);
        assertThat(stats.averageLandingAccuracy()).isCloseTo(0.32, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(stats.averageTicksPerObstacle()).isCloseTo(18.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(stats.byMovementType()).containsKeys("SPRINT_JUMP", "NARROW_LANDING", "SHORT_JUMP");
        assertThat(stats.byMovementType().get("SPRINT_JUMP").attempts()).isEqualTo(3);
        assertThat(stats.byMovementType().get("SPRINT_JUMP").successes()).isEqualTo(2);
        assertThat(stats.byObstacleType()).containsKey("NARROW_LANDING:LEFT");
        assertThat(stats.failureCounts()).containsEntry("FELL_SHORT", 2).containsEntry("OVERSHOT", 1);
        assertThat(stats.mostCommonFailure()).isEqualTo("FELL_SHORT");
        List<String> lines = stats.lines();
        assertThat(lines).isNotEmpty();
        assertThat(lines.stream().anyMatch(line -> line.contains("By movement type"))).isTrue();
        assertThat(lines.stream().anyMatch(line -> line.contains("SPRINT_JUMP"))).isTrue();
    }

    @Test
    void improvementIsMeasuredFromPreviousAndCurrentSessionCounts() {
        List<AttemptRecord> attempts = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            AttemptOutcome outcome = i < 4 ? AttemptOutcome.SUCCESS : AttemptOutcome.FAILURE;
            attempts.add(record(
                outcome,
                outcome == AttemptOutcome.SUCCESS ? FailureReason.NONE : FailureReason.FELL_SHORT,
                MovementType.SPRINT_JUMP, Direction8.AHEAD,
                outcome == AttemptOutcome.SUCCESS ? 0.85 : 0.0, 20, outcome == AttemptOutcome.SUCCESS ? 0.0 : 0.4, 0.0
            ));
        }
        TrainingSession previous = session("prev", 5, 1);
        TrainingSession current = session("cur", 5, 4);
        PerformanceStats stats = analyzer.analyze(
            attempts, List.of(previous, current), new StrategyMemory(), current, 2000L
        );
        assertThat(stats.hasImprovement()).isTrue();
        assertThat(stats.improvementPercent()).isCloseTo(60.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(stats.currentSessionSuccessRate()).isCloseTo(0.8, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(stats.previousSessionsSuccessRate()).isCloseTo(0.2, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(stats.previousSessionsAttempts()).isEqualTo(5);
        assertThat(stats.previousSessionsSuccesses()).isEqualTo(1);
        assertThat(stats.currentSessionSeconds()).isEqualTo(10.0);
        assertThat(stats.lines().stream().anyMatch(line -> line.contains("+60.0 points"))).isTrue();

        TrainingSession tooSmall = session("small", 3, 3);
        PerformanceStats early = analyzer.analyze(
            attempts, List.of(previous, tooSmall), new StrategyMemory(), tooSmall, 3000L
        );
        assertThat(early.hasImprovement()).isFalse();
        assertThat(early.improvementPercent()).isZero();
    }
}

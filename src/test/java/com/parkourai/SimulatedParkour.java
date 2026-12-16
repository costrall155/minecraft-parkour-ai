package com.parkourai;

import com.parkourai.core.learning.Adjustment;
import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.learning.StatsAccumulator;
import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.SurfaceCell;
import com.parkourai.core.model.TrainingSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deterministic simulated parkour environment. Outcomes come from a simple jump-distance model
 * driven by the real plan parameters, then the real learning engine and strategy memory decide
 * the next plan. No results are invented or injected into the statistics.
 */
final class SimulatedParkour {
    private static final double WALK_REACH = 1.75;
    private static final double SPRINT_REACH = 2.45;
    private static final double BASE_JUMP_EDGE = 0.35;
    private static final double EDGE_STEP_PER_TICK = 0.08;

    record Obstacle(
        String name,
        Platform current,
        Platform target,
        double gap,
        double heightDelta,
        Direction8 direction,
        MovementType movementType,
        double minLanding,
        double maxLanding
    ) {
        ObstacleContext context() {
            return ObstacleContext.of(gap, heightDelta, direction, target, movementType);
        }

        String contextKey() {
            return context().key();
        }
    }

    record SimResult(
        AttemptOutcome outcome,
        FailureReason reason,
        double landingOffset,
        double shortfall,
        double overshoot,
        double accuracy
    ) {
    }

    record SimAttempt(
        int lap,
        String obstacle,
        AttemptOutcome outcome,
        FailureReason reason,
        StrategyPlan plan,
        String planKey,
        double landingOffset
    ) {
    }

    record RunResult(
        List<SimAttempt> trace,
        StrategyMemory memory,
        PerformanceStats stats,
        int successes,
        int failures,
        long elapsedMillis
    ) {
        double successRateOfLast(int count) {
            if (trace.isEmpty()) {
                return 0.0;
            }
            int from = Math.max(0, trace.size() - count);
            return rate(trace.subList(from, trace.size()));
        }

        double successRateOfFirst(int count) {
            if (trace.isEmpty()) {
                return 0.0;
            }
            return rate(trace.subList(0, Math.min(count, trace.size())));
        }
    }

    static double rate(List<SimAttempt> attempts) {
        if (attempts.isEmpty()) {
            return 0.0;
        }
        long successes = attempts.stream().filter(a -> a.outcome() == AttemptOutcome.SUCCESS).count();
        return (double) successes / attempts.size();
    }

    static List<Obstacle> course() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform ahead = TestFixtures.block(0, 4, 2, 2);
        Platform narrow = TestFixtures.narrow(1, 0, 3);
        Platform diagonal = new Platform(List.of(
            new SurfaceCell(
                3, 0, 3, 1.0,
                3.41421356, 4.91421356, 3.41421356, 6.41421356,
                BlockKind.FULL, true, "sim-diagonal-a"
            ),
            new SurfaceCell(
                4, 0, 3, 1.0,
                4.91421356, 6.41421356, 3.41421356, 6.41421356,
                BlockKind.FULL, true, "sim-diagonal-b"
            )
        ));
        Platform slab = new Platform(List.of(TestFixtures.slabCell(0, 0, 2)));
        return List.of(
            new Obstacle("sprint-gap-2.0", start, ahead, 2.0, 0.0, Direction8.AHEAD,
                MovementType.SPRINT_JUMP, 0.20, 1.80),
            new Obstacle("narrow-gap-1.0", start, narrow, 1.0, 0.0, Direction8.AHEAD,
                MovementType.NARROW_LANDING, 0.10, 0.35),
            new Obstacle("diagonal-gap-2.0", start, diagonal, 2.0, 0.0, Direction8.AHEAD_LEFT,
                MovementType.DIAGONAL_JUMP, 0.20, 1.80),
            new Obstacle("slab-step", start, slab, 0.0, -0.5, Direction8.AHEAD,
                MovementType.SLAB_NAV, 0.0, 1.0)
        );
    }

    static SimResult simulate(Obstacle obstacle, StrategyPlan plan) {
        if (obstacle.gap() <= 0.06) {
            if (obstacle.heightDelta() < -1.5) {
                return new SimResult(AttemptOutcome.FAILURE, FailureReason.FELL_OFF_PLATFORM, 0.0, 0.0, 0.0, 0.0);
            }
            return new SimResult(AttemptOutcome.SUCCESS, FailureReason.NONE, 0.6, 0.0, 0.0, 0.95);
        }
        if (!plan.movementType().isJump()) {
            return new SimResult(AttemptOutcome.FAILURE, FailureReason.WRONG_TAKEOFF, 0.0, 0.0, 0.0, 0.0);
        }
        double jumpEdge = clamp(BASE_JUMP_EDGE - plan.takeoffTicks() * EDGE_STEP_PER_TICK, 0.05, 0.65);
        boolean sprint = plan.sprint() && !obstacle.target().narrow();
        double baseReach = (sprint ? SPRINT_REACH : WALK_REACH) * (0.70 + 0.30 * plan.approachSpeed());
        double offset = baseReach - obstacle.gap() - jumpEdge;

        if (offset < obstacle.minLanding()) {
            double shortfall = obstacle.minLanding() - offset;
            return new SimResult(AttemptOutcome.FAILURE, FailureReason.FELL_SHORT, offset, shortfall, 0.0, 0.0);
        }
        if (offset > obstacle.maxLanding()) {
            double overshoot = offset - obstacle.maxLanding();
            return new SimResult(AttemptOutcome.FAILURE, FailureReason.OVERSHOT, offset, 0.0, overshoot, 0.0);
        }
        double center = (obstacle.minLanding() + obstacle.maxLanding()) * 0.5;
        double span = Math.max(0.05, obstacle.maxLanding() - obstacle.minLanding());
        double accuracy = Math.max(0.1, Math.min(1.0, 1.0 - Math.abs(offset - center) / span));
        return new SimResult(AttemptOutcome.SUCCESS, FailureReason.NONE, offset, 0.0, 0.0, accuracy);
    }

    static RunResult run(int laps, MovementProfile profile) {
        List<Obstacle> course = course();
        StrategyMemory memory = new StrategyMemory();
        LearningEngine learner = new LearningEngine();
        StatsAccumulator stats = new StatsAccumulator();
        List<SimAttempt> trace = new ArrayList<>();
        long now = 1000L;
        int successes = 0;
        int failures = 0;
        for (int lap = 0; lap < laps; lap++) {
            for (Obstacle obstacle : course) {
                ObstacleContext context = obstacle.context();
                StrategyPlan plan = memory.planForContext(context);
                if (plan.movementType() != obstacle.movementType()) {
                    plan = plan.withMovementType(obstacle.movementType());
                }
                SimResult result = simulate(obstacle, plan);
                AttemptOutcome outcome = result.outcome();
                AttemptMetrics metrics = new AttemptMetrics(
                    obstacle.gap(),
                    obstacle.heightDelta(),
                    obstacle.gap() + Math.abs(result.landingOffset()),
                    result.accuracy(),
                    plan.sprint() ? 0.3 : 0.2,
                    20,
                    true,
                    obstacle.movementType(),
                    obstacle.direction(),
                    result.overshoot(),
                    result.shortfall(),
                    1.2 + Math.max(0.0, obstacle.heightDelta()),
                    0.0,
                    result.reason()
                );
                Adjustment adjustment = learner.adjust(plan, metrics, outcome, context, profile);
                if (outcome == AttemptOutcome.SUCCESS) {
                    memory.recordSuccess(context.key(), plan, metrics.landingAccuracy(), now);
                    successes++;
                } else {
                    memory.recordFailure(context.key(), plan, adjustment.nextPlan(), result.reason(), metrics, now);
                    failures++;
                }
                stats.add(new AttemptRecord(
                    0L, "sim-session", context.key(), outcome, result.reason(), adjustment.explanation(),
                    metrics, plan, plan.version(), "sim", now
                ));
                trace.add(new SimAttempt(lap, obstacle.name(), outcome, result.reason(), plan, plan.parameterKey(), result.landingOffset()));
                now += 1000L;
                if (outcome != AttemptOutcome.SUCCESS) {
                    break;
                }
            }
        }
        stats.updateStrategies(memory);
        TrainingSession session = new TrainingSession(
            "sim-session", "simulated", "sim", 0L, now, now - 0L,
            successes + failures, successes, failures, 0,
            false, false, "", false, 0, 0, 0, now
        );
        return new RunResult(List.copyOf(trace), memory, stats.build(session), successes, failures, now);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

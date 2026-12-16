package com.parkourai;

import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.StrategyRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SimulationTest {
    @Test
    void repeatedSimulatedCourseImprovesSuccessRateThroughRealLearning() {
        int laps = 26;
        SimulatedParkour.RunResult result = SimulatedParkour.run(laps, MovementProfile.BALANCED);
        List<SimulatedParkour.SimAttempt> trace = result.trace();

        assertThat(trace).isNotEmpty();
        assertThat(result.successes() + result.failures()).isEqualTo(trace.size());
        PerformanceStats stats = result.stats();
        assertThat(stats.totalAttempts()).isEqualTo(trace.size());
        assertThat(stats.successes()).isEqualTo(result.successes());
        assertThat(stats.failures()).isEqualTo(result.failures());
        assertThat(stats.successRate()).isCloseTo(
            (double) result.successes() / trace.size(),
            org.assertj.core.data.Offset.offset(1e-9)
        );

        double earlyRate = result.successRateOfFirst(10);
        double lateRate = result.successRateOfLast(20);
        assertThat(earlyRate).isLessThan(0.75);
        assertThat(lateRate).isGreaterThanOrEqualTo(0.95);
        assertThat(lateRate).isGreaterThan(earlyRate + 0.20);

        assertThat(result.memory().size()).isEqualTo(4);
        assertThat(result.memory().verifiedCount()).isEqualTo(4);
        assertThat(stats.verifiedStrategies()).isEqualTo(4);
        assertThat(stats.totalStrategies()).isEqualTo(4);

        // Every obstacle except the slab step needs at least one real failed attempt before success.
        Map<String, List<SimulatedParkour.SimAttempt>> byObstacle = new LinkedHashMap<>();
        for (SimulatedParkour.SimAttempt attempt : trace) {
            byObstacle.computeIfAbsent(attempt.obstacle(), key -> new ArrayList<>()).add(attempt);
        }
        for (String name : List.of("sprint-gap-2.0", "narrow-gap-1.0", "diagonal-gap-2.0")) {
            List<SimulatedParkour.SimAttempt> attempts = byObstacle.get(name);
            assertThat(attempts).as(name).isNotNull();
            int firstSuccess = firstSuccessIndex(attempts);
            assertThat(firstSuccess).as(name + " failures before success").isGreaterThan(0);
            assertThat(attempts.get(firstSuccess).outcome()).isEqualTo(AttemptOutcome.SUCCESS);
        }
        List<SimulatedParkour.SimAttempt> slabAttempts = byObstacle.get("slab-step");
        assertThat(slabAttempts).isNotEmpty();
        assertThat(slabAttempts).allMatch(a -> a.outcome() == AttemptOutcome.SUCCESS);
    }

    @Test
    void successfulPlanIsReusedOnLaterAttemptsForEachObstacle() {
        SimulatedParkour.RunResult result = SimulatedParkour.run(20, MovementProfile.BALANCED);
        Map<String, List<SimulatedParkour.SimAttempt>> byObstacle = new LinkedHashMap<>();
        for (SimulatedParkour.SimAttempt attempt : result.trace()) {
            byObstacle.computeIfAbsent(attempt.obstacle(), key -> new ArrayList<>()).add(attempt);
        }
        for (Map.Entry<String, List<SimulatedParkour.SimAttempt>> entry : byObstacle.entrySet()) {
            List<SimulatedParkour.SimAttempt> attempts = entry.getValue();
            int firstSuccess = firstSuccessIndex(attempts);
            assertThat(firstSuccess).as(entry.getKey()).isGreaterThanOrEqualTo(0);
            String learnedKey = attempts.get(firstSuccess).planKey();
            for (int i = firstSuccess; i < attempts.size(); i++) {
                SimulatedParkour.SimAttempt attempt = attempts.get(i);
                assertThat(attempt.outcome()).as(entry.getKey() + " attempt " + i).isEqualTo(AttemptOutcome.SUCCESS);
                assertThat(attempt.planKey()).as(entry.getKey() + " attempt " + i).isEqualTo(learnedKey);
            }
        }
    }

    @Test
    void differentObstaclesLearnDifferentContextualAdjustments() {
        SimulatedParkour.RunResult result = SimulatedParkour.run(20, MovementProfile.BALANCED);
        List<SimulatedParkour.Obstacle> course = SimulatedParkour.course();
        for (SimulatedParkour.Obstacle obstacle : course) {
            StrategyRecord record = result.memory().get(obstacle.contextKey());
            assertThat(record).as(obstacle.name()).isNotNull();
            assertThat(record.verified()).as(obstacle.name()).isTrue();
            assertThat(record.verifiedPlan()).as(obstacle.name()).isNotNull();
        }
        StrategyPlan sprint = result.memory().get(course.get(0).contextKey()).verifiedPlan();
        StrategyPlan narrow = result.memory().get(course.get(1).contextKey()).verifiedPlan();
        StrategyPlan diagonal = result.memory().get(course.get(2).contextKey()).verifiedPlan();
        StrategyPlan slab = result.memory().get(course.get(3).contextKey()).verifiedPlan();

        assertThat(sprint.takeoffTicks()).isEqualTo(2);
        assertThat(sprint.sprint()).isTrue();
        assertThat(sprint.movementType()).isEqualTo(MovementType.SPRINT_JUMP);

        assertThat(narrow.takeoffTicks()).isEqualTo(-1);
        assertThat(narrow.approachSpeed()).isLessThan(1.0);
        assertThat(narrow.movementType()).isEqualTo(MovementType.NARROW_LANDING);

        assertThat(diagonal.sprint()).isTrue();
        assertThat(diagonal.takeoffTicks()).isEqualTo(2);
        assertThat(diagonal.movementType()).isEqualTo(MovementType.DIAGONAL_JUMP);

        assertThat(slab.movementType()).isEqualTo(MovementType.SLAB_NAV);
        assertThat(slab.parameterKey()).isNotEqualTo(sprint.parameterKey());
        assertThat(narrow.parameterKey()).isNotEqualTo(sprint.parameterKey());
        assertThat(diagonal.parameterKey()).isNotEqualTo(sprint.parameterKey());
    }

    @Test
    void simulationIsDeterministic() {
        SimulatedParkour.RunResult first = SimulatedParkour.run(18, MovementProfile.BALANCED);
        SimulatedParkour.RunResult second = SimulatedParkour.run(18, MovementProfile.BALANCED);
        assertThat(first.trace().size()).isEqualTo(second.trace().size());
        for (int i = 0; i < first.trace().size(); i++) {
            SimulatedParkour.SimAttempt a = first.trace().get(i);
            SimulatedParkour.SimAttempt b = second.trace().get(i);
            assertThat(a.obstacle()).isEqualTo(b.obstacle());
            assertThat(a.outcome()).isEqualTo(b.outcome());
            assertThat(a.reason()).isEqualTo(b.reason());
            assertThat(a.planKey()).isEqualTo(b.planKey());
            assertThat(a.landingOffset()).isCloseTo(b.landingOffset(), org.assertj.core.data.Offset.offset(1e-9));
        }
    }

    @Test
    void longSimulatedSessionKeepsLearningWithoutAnAttemptCap() {
        SimulatedParkour.RunResult result = SimulatedParkour.run(150, MovementProfile.BALANCED);
        List<SimulatedParkour.SimAttempt> trace = result.trace();
        assertThat(trace.size()).isGreaterThan(550);
        assertThat(result.memory().size()).isEqualTo(4);
        assertThat(result.memory().verifiedCount()).isEqualTo(4);
        assertThat(result.stats().verifiedStrategies()).isEqualTo(4);
        assertThat(result.stats().totalAttempts()).isEqualTo(trace.size());
        assertThat(result.successRateOfLast(100)).isGreaterThanOrEqualTo(0.99);
        long lateFailures = trace.subList(trace.size() - 100, trace.size()).stream()
            .filter(a -> a.outcome() != AttemptOutcome.SUCCESS).count();
        assertThat(lateFailures).isZero();

        long successCount = trace.stream().filter(a -> a.outcome() == AttemptOutcome.SUCCESS).count();
        assertThat(result.successes()).isEqualTo((int) successCount);
        assertThat(result.failures()).isEqualTo(trace.size() - (int) successCount);
        for (SimulatedParkour.SimAttempt attempt : trace) {
            if (attempt.outcome() == AttemptOutcome.FAILURE) {
                assertThat(attempt.reason()).isIn(FailureReason.FELL_SHORT, FailureReason.OVERSHOT);
            }
        }
    }

    @Test
    void simulationDoesNotDependOnProfileToHideFailures() {
        for (MovementProfile profile : MovementProfile.values()) {
            SimulatedParkour.RunResult result = SimulatedParkour.run(16, profile);
            assertThat(result.successRateOfLast(20)).as(profile.name()).isGreaterThanOrEqualTo(0.95);
            assertThat(result.stats().totalAttempts()).isEqualTo(result.trace().size());
        }
    }

    private static int firstSuccessIndex(List<SimulatedParkour.SimAttempt> attempts) {
        for (int i = 0; i < attempts.size(); i++) {
            if (attempts.get(i).outcome() == AttemptOutcome.SUCCESS) {
                return i;
            }
        }
        return -1;
    }
}

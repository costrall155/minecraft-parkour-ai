package com.parkourai;

import com.parkourai.core.learning.Adjustment;
import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.StrategyRecord;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StrategyMemoryTest {
    private final LearningEngine learner = new LearningEngine();

    private static ObstacleContext context(double gap) {
        Platform target = TestFixtures.block(0, 4, 2, 2);
        return ObstacleContext.of(gap, 0.0, Direction8.AHEAD, target, MovementType.SPRINT_JUMP);
    }

    private static AttemptMetrics failureMetrics(FailureReason reason, double gap) {
        return new AttemptMetrics(
            gap, 0.0, 2.2, 0.0, 0.3, 20, true,
            MovementType.SPRINT_JUMP, Direction8.AHEAD,
            reason == FailureReason.OVERSHOT ? 0.6 : 0.0,
            reason == FailureReason.FELL_SHORT ? 0.7 : 0.0,
            1.5, 0.0, reason
        );
    }

    @Test
    void failureStoresAChangedPlanForRetry() {
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext ctx = context(2.6);
        StrategyPlan baseline = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        Adjustment adjustment = learner.adjust(
            baseline, failureMetrics(FailureReason.FELL_SHORT, 2.6),
            AttemptOutcome.FAILURE, ctx, MovementProfile.BALANCED
        );
        assertThat(adjustment.changed()).isTrue();
        memory.recordFailure(ctx.key(), baseline, adjustment.nextPlan(), FailureReason.FELL_SHORT,
            failureMetrics(FailureReason.FELL_SHORT, 2.6), 1000L);
        StrategyRecord record = memory.get(ctx.key());
        assertThat(record).isNotNull();
        assertThat(record.candidatePlan().parameterKey()).isNotEqualTo(baseline.parameterKey());
        assertThat(record.lastFailedPlanKey()).isEqualTo(baseline.parameterKey());
        assertThat(record.nextPlan().parameterKey()).isEqualTo(adjustment.nextPlan().parameterKey());
        assertThat(record.failures()).isEqualTo(1);
        assertThat(record.lastFailure()).isEqualTo("FELL_SHORT");
    }

    @Test
    void successfulStrategyIsReusedAndVerifiedAfterRepeatedSuccesses() {
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext ctx = context(2.0);
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true).withTakeoffTicks(2);
        for (int i = 0; i < 3; i++) {
            memory.recordSuccess(ctx.key(), plan, 0.9, 1000L + i * 100L);
        }
        StrategyRecord record = memory.get(ctx.key());
        assertThat(record.verified()).isTrue();
        assertThat(record.verifiedPlan()).isNotNull();
        assertThat(record.verifiedPlan().parameterKey()).isEqualTo(plan.parameterKey());
        assertThat(record.successRate()).isEqualTo(1.0);
        assertThat(record.candidateSuccesses()).isEqualTo(3);
        assertThat(memory.verifiedCount()).isEqualTo(1);
        assertThat(memory.bestStrategy()).contains(ctx.key());

        StrategyPlan next = memory.planForContext(ctx);
        assertThat(next.parameterKey()).isEqualTo(plan.parameterKey());
    }

    @Test
    void verifiedPlanIsNeverOverwrittenByFailedExperiments() {
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext ctx = context(2.0);
        StrategyPlan verifiedPlan = StrategyPlan.baseline(MovementType.SPRINT_JUMP)
            .withSprint(true).withTakeoffTicks(2);
        for (int i = 0; i < 3; i++) {
            memory.recordSuccess(ctx.key(), verifiedPlan, 0.95, 1000L + i);
        }
        StrategyRecord verifiedRecord = memory.get(ctx.key());
        assertThat(verifiedRecord.verified()).isTrue();
        String verifiedKey = verifiedRecord.verifiedPlan().parameterKey();

        StrategyPlan experiment = verifiedPlan.withTakeoffTicks(-1);
        for (int i = 0; i < 4; i++) {
            memory.recordFailure(ctx.key(), verifiedPlan, experiment,
                FailureReason.FELL_SHORT, failureMetrics(FailureReason.FELL_SHORT, 2.0), 2000L + i);
            StrategyRecord after = memory.get(ctx.key());
            assertThat(after.verified()).isTrue();
            assertThat(after.verifiedPlan().parameterKey()).isEqualTo(verifiedKey);
            assertThat(after.verifiedPlan().parameterKey()).isNotEqualTo(experiment.parameterKey());
        }
        // When the experiment also fails, retry falls back to the protected verified plan.
        memory.recordFailure(ctx.key(), experiment, experiment,
            FailureReason.FELL_SHORT, failureMetrics(FailureReason.FELL_SHORT, 2.0), 3000L);
        StrategyRecord after = memory.get(ctx.key());
        assertThat(after.verifiedPlan().parameterKey()).isEqualTo(verifiedKey);
        assertThat(after.nextPlan().parameterKey()).isEqualTo(verifiedKey);
    }

    @Test
    void learningIsContextualForDifferentObstacles() {
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext small = context(2.0);
        ObstacleContext large = context(3.1);
        StrategyPlan baseline = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        Adjustment adjustment = learner.adjust(
            baseline, failureMetrics(FailureReason.FELL_SHORT, 3.1),
            AttemptOutcome.FAILURE, large, MovementProfile.BALANCED
        );
        memory.recordFailure(large.key(), baseline, adjustment.nextPlan(),
            FailureReason.FELL_SHORT, failureMetrics(FailureReason.FELL_SHORT, 3.1), 1000L);
        assertThat(memory.size()).isEqualTo(1);
        assertThat(memory.get(small.key())).isNull();
        assertThat(memory.planForContext(small).parameterKey()).isEqualTo(baseline.parameterKey());
        assertThat(memory.planForContext(large).parameterKey())
            .isEqualTo(adjustment.nextPlan().parameterKey());
        assertThat(memory.planForContext(large).parameterKey())
            .isNotEqualTo(memory.planForContext(small).parameterKey());
    }

    @Test
    void learningHasNoSmallAttemptLimit() {
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext ctx = context(2.0);
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        for (int i = 0; i < 180; i++) {
            memory.recordSuccess(ctx.key(), plan, 0.8, 1000L + i);
        }
        StrategyRecord record = memory.get(ctx.key());
        assertThat(record.successes()).isEqualTo(180);
        assertThat(record.verified()).isTrue();
        assertThat(record.version()).isGreaterThanOrEqualTo(2);
        assertThat(memory.size()).isEqualTo(1);
    }

    @Test
    void loadFromRestoresVerifiedRecords() {
        StrategyMemory source = new StrategyMemory();
        ObstacleContext ctx = context(2.0);
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        for (int i = 0; i < 3; i++) {
            source.recordSuccess(ctx.key(), plan, 0.9, 1000L + i);
        }
        StrategyMemory restored = new StrategyMemory();
        restored.loadFrom(source.all());
        assertThat(restored.size()).isEqualTo(1);
        assertThat(restored.verifiedCount()).isEqualTo(1);
        assertThat(restored.get(ctx.key()).verifiedPlan().parameterKey()).isEqualTo(plan.parameterKey());
    }
}

package com.parkourai;

import com.parkourai.core.learning.Adjustment;
import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.StrategyPlan;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LearningEngineTest {
    @Test
    void failureProducesChangedBoundedPlan() {
        LearningEngine engine = new LearningEngine();
        StrategyPlan baseline = StrategyPlan.baseline();
        AttemptMetrics metrics = new AttemptMetrics(
            2.6, 0.0, 1.1, 0.4, 2.0, 20, true,
            MovementType.SPRINT_JUMP, Direction8.AHEAD, 0.0, 0.6, 0.0, 0.0, FailureReason.FELL_SHORT
        );
        Adjustment adjustment = engine.adjust(
            baseline, metrics, AttemptOutcome.FAILURE, null, MovementProfile.BALANCED
        );
        assertThat(adjustment.nextPlan().takeoffTicks()).isBetween(-3, 3);
        assertThat(adjustment.nextPlan().parameterKey()).isNotEqualTo(baseline.parameterKey());
        assertThat(adjustment.nextChange()).isNotBlank();
        assertThat(adjustment.explanation()).contains("short");
    }

    @Test
    void planEncodingRoundTrips() {
        StrategyPlan plan = new StrategyPlan(
            MovementType.LONG_JUMP, 2, true, -1, 3.5f, -2.0f, 0.85, 1, 40, 4, 0.77
        );
        assertThat(StrategyPlan.decode(plan.encode())).isEqualTo(plan);
        assertThat(StrategyPlan.decode("0,true,0,0.0").sprint()).isTrue();
    }

    @Test
    void successKeepsParametersAndRaisesConfidence() {
        LearningEngine engine = new LearningEngine();
        StrategyPlan plan = StrategyPlan.baseline().withConfidence(0.5);
        AttemptMetrics metrics = new AttemptMetrics(
            1.5, 0.0, 0.1, 0.8, 0.7, 12, true,
            MovementType.NORMAL_JUMP, Direction8.AHEAD, 0.0, 0.0, 0.0, 0.0, FailureReason.NONE
        );
        Adjustment adjustment = engine.adjust(
            plan, metrics, AttemptOutcome.SUCCESS, null, MovementProfile.BALANCED
        );
        assertThat(adjustment.nextPlan().parameterKey()).isEqualTo(plan.parameterKey());
        assertThat(adjustment.nextPlan().confidence()).isGreaterThan(plan.confidence());
    }
}

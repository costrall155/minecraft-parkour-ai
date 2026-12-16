package com.parkourai;

import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.model.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LearningEngineTest {
    @Test void failureProducesBoundedChangedPlan() {
        var engine = new LearningEngine();
        var next = engine.adjust(StrategyPlan.baseline(), new AttemptMetrics(3,0,1.1,3,20,true), "FAILURE");
        assertThat(next.takeoffTicks()).isBetween(-3,3);
        assertThat(next.sprint()).isTrue();
    }
    @Test void verifiedPlanEncodingRoundTrips() {
        var plan = new StrategyPlan(2,true,-1,3.5f);
        assertThat(StrategyPlan.decode(plan.encode())).isEqualTo(plan);
    }
}

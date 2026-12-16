package com.parkourai.core.learning;

import com.parkourai.core.model.StrategyPlan;

public record Adjustment(
    StrategyPlan nextPlan,
    String explanation,
    String nextChange,
    boolean changed,
    double accuracyDelta,
    boolean improved
) {
}

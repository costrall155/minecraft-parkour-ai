package com.parkourai.core.learning;

import com.parkourai.core.model.*;

public final class LearningEngine {
    public StrategyPlan adjust(StrategyPlan previous, AttemptMetrics metrics, String outcome) {
        if ("SUCCESS".equals(outcome)) return previous;
        int timing = previous.takeoffTicks();
        boolean sprint = previous.sprint();
        int strafe = previous.strafe();
        float aim = previous.aimOffset();
        if (metrics.landingDistance() > 0.75) {
            timing = Math.min(3, timing + 1);
            sprint = true;
        } else if (metrics.landingDistance() < 0.30) {
            timing = Math.max(-3, timing - 1);
        }
        if (Math.abs(metrics.gap()) > 2.7) sprint = true;
        if (metrics.heightDelta() > 0.8) timing = Math.min(3, timing + 1);
        return new StrategyPlan(timing, sprint, strafe, aim);
    }

    public String explain(AttemptMetrics m, String outcome) {
        if ("SUCCESS".equals(outcome)) return "Landed on the selected platform.";
        if (!m.clean()) return "Attempt excluded from learning because the world or player state changed.";
        if (m.landingDistance() > 0.75) return "The jump fell short. The next plan will delay takeoff or preserve sprint speed.";
        if (m.landingDistance() < 0.30) return "The jump overshot. The next plan will adjust takeoff timing.";
        return "The attempt missed. The next plan makes a small bounded timing adjustment.";
    }
}

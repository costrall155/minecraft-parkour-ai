package com.parkourai.core.model;

import java.util.Locale;

public enum MovementProfile {
    CONSERVATIVE(6.0, 0.8, 1.5, 2.0, 2.40, 3.50, 0.20, 1.5, 0.30, 120),
    BALANCED(9.0, 1.2, 2.0, 1.6, 2.55, 3.65, 0.40, 1.2, 0.25, 100),
    SKILLED(12.0, 1.8, 2.8, 1.3, 2.70, 3.80, 0.60, 1.0, 0.20, 80),
    EXPERIMENTAL(15.0, 2.5, 3.5, 1.2, 2.80, 3.90, 0.80, 0.9, 0.15, 100);

    private final double maxTurnSpeed;
    private final double turnAcceleration;
    private final double turnDeceleration;
    private final double sprintGapThreshold;
    private final double walkMaxGap;
    private final double sprintMaxGap;
    private final double riskTolerance;
    private final double narrowReleaseDistance;
    private final double landingMargin;
    private final int maxWaitTicks;

    MovementProfile(
        double maxTurnSpeed,
        double turnAcceleration,
        double turnDeceleration,
        double sprintGapThreshold,
        double walkMaxGap,
        double sprintMaxGap,
        double riskTolerance,
        double narrowReleaseDistance,
        double landingMargin,
        int maxWaitTicks
    ) {
        this.maxTurnSpeed = maxTurnSpeed;
        this.turnAcceleration = turnAcceleration;
        this.turnDeceleration = turnDeceleration;
        this.sprintGapThreshold = sprintGapThreshold;
        this.walkMaxGap = walkMaxGap;
        this.sprintMaxGap = sprintMaxGap;
        this.riskTolerance = riskTolerance;
        this.narrowReleaseDistance = narrowReleaseDistance;
        this.landingMargin = landingMargin;
        this.maxWaitTicks = maxWaitTicks;
    }

    public double maxTurnSpeed() {
        return maxTurnSpeed;
    }

    public double turnAcceleration() {
        return turnAcceleration;
    }

    public double turnDeceleration() {
        return turnDeceleration;
    }

    public double sprintGapThreshold() {
        return sprintGapThreshold;
    }

    public double walkMaxGap() {
        return walkMaxGap;
    }

    public double sprintMaxGap() {
        return sprintMaxGap;
    }

    public double riskTolerance() {
        return riskTolerance;
    }

    public double narrowReleaseDistance() {
        return narrowReleaseDistance;
    }

    public double landingMargin() {
        return landingMargin;
    }

    public int maxWaitTicks() {
        return maxWaitTicks;
    }

    public double maxGap(double heightDelta, boolean sprint) {
        double base = sprint ? sprintMaxGap : walkMaxGap;
        if (heightDelta > 0.0) {
            base -= heightDelta * 1.15;
        } else {
            base += Math.min(1.0, -heightDelta * 0.45);
        }
        return Math.max(0.0, base);
    }

    public boolean canReach(double gap, double heightDelta, boolean sprint, boolean stairOrSlab) {
        if (gap <= 0.06) {
            // Adjacent block: step up 0.6 without a jump, or jump up to 1.05.
            return heightDelta <= 1.05 && heightDelta >= -4.0;
        }
        if (heightDelta > 1.25) {
            return false;
        }
        if (heightDelta < -4.0) {
            return false;
        }
        return gap <= maxGap(heightDelta, sprint);
    }

    public static MovementProfile fromName(String name) {
        if (name == null || name.isBlank()) {
            return BALANCED;
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return BALANCED;
        }
    }

    public MovementProfile next() {
        MovementProfile[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}

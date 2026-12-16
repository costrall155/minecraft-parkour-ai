package com.parkourai.core.model;

public record AttemptMetrics(
    double gap,
    double heightDelta,
    double landingDistance,
    double landingAccuracy,
    double takeoffSpeed,
    int ticks,
    boolean clean,
    MovementType movementType,
    Direction8 direction,
    double overshoot,
    double shortfall,
    double maxHeight,
    double lateralError,
    FailureReason failureReason
) {
    public AttemptMetrics {
        if (movementType == null) {
            movementType = MovementType.NORMAL_JUMP;
        }
        if (direction == null) {
            direction = Direction8.AHEAD;
        }
        if (failureReason == null) {
            failureReason = FailureReason.NONE;
        }
        landingAccuracy = Math.max(0.0, Math.min(1.0, landingAccuracy));
        ticks = Math.max(0, ticks);
    }

    public AttemptMetrics(
        double gap,
        double heightDelta,
        double landingDistance,
        double takeoffSpeed,
        int ticks,
        boolean clean
    ) {
        this(gap, heightDelta, landingDistance, 0.0, takeoffSpeed, ticks, clean,
            MovementType.NORMAL_JUMP, Direction8.AHEAD, 0.0, 0.0, 0.0, 0.0, FailureReason.NONE);
    }

    public AttemptMetrics withFailureReason(FailureReason reason) {
        return new AttemptMetrics(
            gap, heightDelta, landingDistance, landingAccuracy, takeoffSpeed, ticks, clean,
            movementType, direction, overshoot, shortfall, maxHeight, lateralError, reason
        );
    }

    public AttemptMetrics withLandingDetails(
        double newLandingAccuracy,
        double newOvershoot,
        double newShortfall,
        double newLateralError
    ) {
        return new AttemptMetrics(
            gap, heightDelta, landingDistance, newLandingAccuracy, takeoffSpeed, ticks, clean,
            movementType, direction, newOvershoot, newShortfall, maxHeight, newLateralError, failureReason
        );
    }
}

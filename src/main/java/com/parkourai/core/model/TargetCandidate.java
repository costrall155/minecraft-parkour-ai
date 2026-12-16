package com.parkourai.core.model;

public record TargetCandidate(
    Platform platform,
    double gap,
    double heightDelta,
    Direction8 direction,
    double relativeAngle,
    MovementType movementType,
    double score,
    double landingSafety,
    double headroom,
    Point2 takeoffPoint,
    Point2 landingPoint,
    boolean behind,
    boolean reachable,
    double distanceFromPlayer
) {
    public TargetCandidate {
        if (direction == null) {
            direction = Direction8.AHEAD;
        }
        if (movementType == null) {
            movementType = MovementType.NORMAL_JUMP;
        }
        if (takeoffPoint == null) {
            takeoffPoint = new Point2(0.0, 0.0);
        }
        if (landingPoint == null) {
            landingPoint = platform == null ? new Point2(0.0, 0.0) : platform.center();
        }
    }

    public String key() {
        return platform == null ? "" : platform.id();
    }

    public double targetX() {
        return landingPoint.x();
    }

    public double targetZ() {
        return landingPoint.z();
    }

    public double targetY() {
        return platform == null ? 0.0 : platform.topY();
    }
}

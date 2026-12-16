package com.parkourai.core.control;

import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TargetCandidate;

public final class AttemptTracker {
    private final Platform startPlatform;
    private final TargetCandidate target;
    private final StrategyPlan plan;
    private final Point3 startPosition;
    private final int startTick;

    private Point3 lastPosition;
    private Point3 takeoffPosition;
    private double takeoffSpeed;
    private double maxHeight;
    private double closestDistance = Double.MAX_VALUE;
    private double shortfall;
    private double overshoot;
    private double lateralError;
    private double bestAccuracy;
    private int ticks;
    private boolean takeoffSeen;
    private boolean touchedTarget;
    private boolean landed;
    private boolean fallen;
    private boolean leftStartPlatform;
    private boolean landedOnOtherPlatform;
    private double landingAccuracy;
    private AttemptOutcome outcome = AttemptOutcome.FAILURE;

    public AttemptTracker(
        Platform startPlatform,
        TargetCandidate target,
        StrategyPlan plan,
        Point3 startPosition,
        int startTick
    ) {
        this.startPlatform = startPlatform;
        this.target = target;
        this.plan = plan == null ? StrategyPlan.baseline() : plan;
        this.startPosition = startPosition == null ? new Point3(0.0, 0.0, 0.0) : startPosition;
        this.lastPosition = this.startPosition;
        this.startTick = startTick;
        this.maxHeight = this.startPosition.y();
    }

    public void markTakeoff(Point3 position, double horizontalSpeed, int tick) {
        if (takeoffSeen || position == null) {
            return;
        }
        takeoffSeen = true;
        takeoffPosition = position;
        takeoffSpeed = Math.max(0.0, horizontalSpeed);
        lastPosition = position;
        ticks = Math.max(ticks, tick - startTick);
    }

    public void update(Point3 position, boolean onGround, double horizontalSpeed, int tick) {
        if (position == null) {
            return;
        }
        lastPosition = position;
        ticks = Math.max(0, tick - startTick);
        maxHeight = Math.max(maxHeight, position.y());

        if (!onGround && horizontalSpeed > 0.0 && !takeoffSeen) {
            markTakeoff(position, horizontalSpeed, tick);
        }
        if (startPlatform != null && !startPlatform.containsAnywhere(position.x(), position.z())) {
            leftStartPlatform = true;
        }
        if (target != null && target.platform() != null) {
            double distance = LandingDetector.distanceToPlatform(target.platform(), position.x(), position.z());
            closestDistance = Math.min(closestDistance, distance);
            if (distance <= 0.05 && Math.abs(position.y() - target.platform().topY()) <= 0.6) {
                touchedTarget = true;
                bestAccuracy = Math.max(bestAccuracy, LandingDetector.landingAccuracy(
                    target.platform(), position.x(), position.z()
                ));
            }
            updateTrajectoryErrors(position);
            if (LandingDetector.isLanded(target.platform(), position.x(), position.y(), position.z(), onGround)) {
                landed = true;
                outcome = AttemptOutcome.SUCCESS;
                landingAccuracy = LandingDetector.landingAccuracy(
                    target.platform(), position.x(), position.z()
                );
            } else if (isFallenFrom(position)) {
                fallen = true;
            }
        }
    }

    private void updateTrajectoryErrors(Point3 position) {
        if (target == null || target.platform() == null) {
            return;
        }
        Point2 origin = takeoffPosition != null
            ? new Point2(takeoffPosition.x(), takeoffPosition.z())
            : new Point2(startPosition.x(), startPosition.z());
        Point2 landing = target.landingPoint();
        double dx = landing.x() - origin.x();
        double dz = landing.z() - origin.z();
        double length = Math.hypot(dx, dz);
        if (length < 1e-6) {
            return;
        }
        double ux = dx / length;
        double uz = dz / length;
        double rx = -uz;
        double rz = ux;
        double px = position.x() - origin.x();
        double pz = position.z() - origin.z();
        double along = px * ux + pz * uz;
        double lateral = Math.abs(px * rx + pz * rz);
        double halfDepth = Math.max(
            0.05,
            (Math.abs(ux) * target.platform().widthX() + Math.abs(uz) * target.platform().widthZ()) * 0.5
        );
        double nearEdge = Math.max(0.0, length - halfDepth);
        double farEdge = length + halfDepth;
        shortfall = Math.max(shortfall, Math.max(0.0, nearEdge - along));
        overshoot = Math.max(overshoot, Math.max(0.0, along - farEdge));
        if (along >= nearEdge - 0.25) {
            lateralError = Math.max(lateralError, lateral);
        }
    }

    private boolean isFallenFrom(Point3 position) {
        double reference = startPosition.y();
        if (target != null && target.platform() != null) {
            reference = Math.min(reference, target.platform().topY());
        }
        return position.y() < reference - 3.0;
    }

    public void markLandedOnOtherPlatform() {
        landedOnOtherPlatform = true;
    }

    public boolean isLanded() {
        return landed;
    }

    public boolean isFallen() {
        return fallen;
    }

    public boolean isTimedOut(int maxTicks) {
        return ticks > maxTicks;
    }

    public boolean hasTakeoff() {
        return takeoffSeen;
    }

    public boolean hasLeftStartPlatform() {
        return leftStartPlatform;
    }

    public double closestDistance() {
        return closestDistance;
    }

    public double takeoffSpeed() {
        return takeoffSpeed;
    }

    public double maxHeight() {
        return maxHeight;
    }

    public int ticks() {
        return ticks;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }

    public FailureReason classifyFailure() {
        if (landed) {
            return FailureReason.NONE;
        }
        if (target == null || target.platform() == null) {
            return FailureReason.UNKNOWN;
        }
        if (!target.platform().hasHeadroom()) {
            return FailureReason.NO_HEADROOM;
        }
        if (landedOnOtherPlatform || (touchedTarget && !landed)) {
            return FailureReason.FELL_OFF_PLATFORM;
        }
        if (!leftStartPlatform && !takeoffSeen) {
            return FailureReason.WRONG_TAKEOFF;
        }
        double maxHalfWidth = Math.max(
            0.05,
            Math.max(target.platform().widthX(), target.platform().widthZ()) * 0.5
        );
        boolean lateralMiss = lateralError > maxHalfWidth + 0.10
            && overshoot <= 0.15
            && shortfall <= 0.35;
        if (lateralMiss) {
            return FailureReason.MISSED_SIDE;
        }
        if (overshoot > 0.15) {
            return FailureReason.OVERSHOT;
        }
        if (shortfall > 0.15) {
            return FailureReason.FELL_SHORT;
        }
        if (closestDistance <= 0.35) {
            return FailureReason.FELL_OFF_PLATFORM;
        }
        if (takeoffSeen && takeoffSpeed < 0.05) {
            return FailureReason.WRONG_TAKEOFF;
        }
        return FailureReason.FELL_SHORT;
    }

    public AttemptMetrics metrics(AttemptOutcome attemptOutcome, FailureReason reason) {
        MovementType movementType = target == null ? MovementType.NORMAL_JUMP : target.movementType();
        Direction8 direction = target == null ? Direction8.AHEAD : target.direction();
        double gap = target == null ? 0.0 : target.gap();
        double heightDelta = target == null ? 0.0 : target.heightDelta();
        double distance = closestDistance == Double.MAX_VALUE
            ? LandingDetector.distanceToPlatform(target == null ? null : target.platform(), startPosition.x(), startPosition.z())
            : closestDistance;
        double accuracy = attemptOutcome == AttemptOutcome.SUCCESS ? landingAccuracy : bestAccuracy;
        boolean clean = attemptOutcome != AttemptOutcome.INVALID;
        return new AttemptMetrics(
            gap,
            heightDelta,
            distance,
            accuracy,
            takeoffSpeed,
            ticks,
            clean,
            movementType,
            direction,
            overshoot,
            shortfall,
            maxHeight,
            lateralError,
            reason == null ? FailureReason.NONE : reason
        );
    }
}

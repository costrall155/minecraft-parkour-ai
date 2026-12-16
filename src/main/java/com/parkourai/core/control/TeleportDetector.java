package com.parkourai.core.control;

import com.parkourai.core.model.Point3;

public final class TeleportDetector {
    private final double maxStep;
    private Point3 lastPosition;
    private boolean hasLast;

    public TeleportDetector() {
        this(8.0);
    }

    public TeleportDetector(double maxStep) {
        this.maxStep = Math.max(2.0, maxStep);
    }

    public boolean isTeleport(Point3 current) {
        if (current == null) {
            return false;
        }
        if (!hasLast) {
            lastPosition = current;
            hasLast = true;
            return false;
        }
        double step = lastPosition.distanceTo(current);
        lastPosition = current;
        return step > maxStep;
    }

    public void setLast(Point3 position) {
        lastPosition = position;
        hasLast = position != null;
    }

    public void reset() {
        lastPosition = null;
        hasLast = false;
    }
}

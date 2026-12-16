package com.parkourai.core.model;

public record Point2(double x, double z) {
    public double distanceTo(Point2 other) {
        return Math.hypot(x - other.x, z - other.z);
    }

    public double distanceTo(double otherX, double otherZ) {
        return Math.hypot(x - otherX, z - otherZ);
    }
}

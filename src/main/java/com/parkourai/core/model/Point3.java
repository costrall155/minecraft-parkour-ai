package com.parkourai.core.model;

public record Point3(double x, double y, double z) {
    public double distanceTo(Point3 other) {
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public double horizontalDistanceTo(Point3 other) {
        return Math.hypot(x - other.x, z - other.z);
    }

    public Point2 horizontal() {
        return new Point2(x, z);
    }
}

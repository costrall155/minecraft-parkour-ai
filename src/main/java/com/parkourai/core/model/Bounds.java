package com.parkourai.core.model;

public record Bounds(
    double minX,
    double minY,
    double minZ,
    double maxX,
    double maxY,
    double maxZ
) {
    public Bounds {
        if (maxX < minX) {
            double swap = minX;
            minX = maxX;
            maxX = swap;
        }
        if (maxY < minY) {
            double swap = minY;
            minY = maxY;
            maxY = swap;
        }
        if (maxZ < minZ) {
            double swap = minZ;
            minZ = maxZ;
            maxZ = swap;
        }
    }

    public static Bounds empty() {
        return new Bounds(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    public static Bounds around(Point3 center, double radius) {
        return new Bounds(
            center.x() - radius,
            center.y() - radius,
            center.z() - radius,
            center.x() + radius,
            center.y() + radius,
            center.z() + radius
        );
    }

    public boolean isValid() {
        return maxX > minX && maxY > minY && maxZ > minZ;
    }

    public boolean contains(Point3 point) {
        return point.x() >= minX && point.x() <= maxX
            && point.y() >= minY && point.y() <= maxY
            && point.z() >= minZ && point.z() <= maxZ;
    }
}

package com.parkourai.core.control;

import com.parkourai.core.model.Platform;

public final class LandingDetector {
    private LandingDetector() {
    }

    public static boolean isLanded(Platform target, double x, double y, double z, boolean onGround) {
        if (target == null || !onGround) {
            return false;
        }
        return target.containsAnywhere(x, z) && Math.abs(y - target.topY()) <= 0.35;
    }

    public static double landingAccuracy(Platform target, double x, double z) {
        if (target == null) {
            return 0.0;
        }
        double halfX = Math.max(0.05, target.widthX() * 0.5);
        double halfZ = Math.max(0.05, target.widthZ() * 0.5);
        double dx = Math.abs(x - target.centerX()) / halfX;
        double dz = Math.abs(z - target.centerZ()) / halfZ;
        double edgeDistance = Math.max(dx, dz);
        return Math.max(0.0, Math.min(1.0, 1.0 - edgeDistance));
    }

    public static double distanceToPlatform(Platform target, double x, double z) {
        if (target == null) {
            return Double.MAX_VALUE;
        }
        double dx = Math.max(target.minX() - x, Math.max(0.0, x - target.maxX()));
        double dz = Math.max(target.minZ() - z, Math.max(0.0, z - target.maxZ()));
        return Math.hypot(dx, dz);
    }
}

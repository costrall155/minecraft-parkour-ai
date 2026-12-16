package com.parkourai.core.sense;

import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.Platform;

public final class Reachability {
    private Reachability() {
    }

    public static double edgeGap(Platform from, Platform to) {
        if (from == null || to == null) {
            return Double.MAX_VALUE;
        }
        double dx = Math.max(0.0, Math.max(from.minX() - to.maxX(), to.minX() - from.maxX()));
        double dz = Math.max(0.0, Math.max(from.minZ() - to.maxZ(), to.minZ() - from.maxZ()));
        return Math.hypot(dx, dz);
    }

    public static boolean canReach(
        Platform from,
        Platform to,
        double gap,
        double heightDelta,
        boolean sprint,
        MovementProfile profile
    ) {
        boolean stairOrSlab = (from != null && (from.kind() == BlockKind.STAIR || from.kind() == BlockKind.SLAB))
            || (to != null && (to.kind() == BlockKind.STAIR || to.kind() == BlockKind.SLAB));
        return profile.canReach(gap, heightDelta, sprint, stairOrSlab);
    }

    public static double maxGap(double heightDelta, boolean sprint, MovementProfile profile) {
        return profile.maxGap(heightDelta, sprint);
    }
}

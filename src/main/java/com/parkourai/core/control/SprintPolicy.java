package com.parkourai.core.control;

import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;

public final class SprintPolicy {
    private SprintPolicy() {
    }

    public static boolean shouldSprint(
        MovementType type,
        double gap,
        double heightDelta,
        Platform target,
        Platform current,
        MovementProfile profile,
        double edgeDistance,
        boolean onGround,
        boolean aligned
    ) {
        if (!onGround || !aligned || target == null || type == null) {
            return false;
        }
        MovementProfile safeProfile = profile == null ? MovementProfile.BALANCED : profile;
        if (target.narrow()) {
            return false;
        }
        if (type == MovementType.NARROW_LANDING
            || type == MovementType.SHORT_JUMP
            || type == MovementType.STAIR_CLIMB
            || type == MovementType.SLAB_NAV
            || type == MovementType.CONTROLLED_STOP
            || type == MovementType.RECOVERY
            || type == MovementType.WAIT_FOR_BLOCK) {
            return false;
        }
        if (current != null && current.narrow()) {
            return false;
        }
        if (gap <= 0.06) {
            return false;
        }
        boolean needed = type == MovementType.SPRINT_JUMP
            || type == MovementType.LONG_JUMP
            || type == MovementType.CONSECUTIVE_JUMP
            || gap >= safeProfile.sprintGapThreshold()
            || (heightDelta > 0.4 && gap > 1.2);
        if (!needed) {
            return false;
        }
        if (edgeDistance < 0.12) {
            return gap > safeProfile.walkMaxGap();
        }
        return true;
    }
}

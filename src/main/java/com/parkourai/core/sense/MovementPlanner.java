package com.parkourai.core.sense;

import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;

public final class MovementPlanner {
    public MovementType choose(
        Platform from,
        Platform to,
        double gap,
        double heightDelta,
        Direction8 direction,
        MovementProfile profile,
        boolean previousWasJump,
        boolean targetDelayed
    ) {
        if (targetDelayed) {
            return MovementType.WAIT_FOR_BLOCK;
        }
        boolean targetStair = to != null && to.kind() == BlockKind.STAIR;
        boolean targetSlab = to != null && to.kind() == BlockKind.SLAB;
        boolean fromStair = from != null && from.kind() == BlockKind.STAIR;
        boolean fromSlab = from != null && from.kind() == BlockKind.SLAB;

        if (gap <= 0.06 && (targetStair || (fromStair && heightDelta <= 1.05))) {
            return MovementType.STAIR_CLIMB;
        }
        if (targetSlab || (fromSlab && gap <= 0.06 && heightDelta <= 0.6)) {
            return MovementType.SLAB_NAV;
        }
        if (heightDelta > 0.5) {
            return MovementType.ASCEND;
        }
        if (heightDelta < -0.5) {
            return MovementType.DESCEND;
        }
        if (direction == Direction8.LEFT || direction == Direction8.RIGHT
            || direction == Direction8.BEHIND_LEFT || direction == Direction8.BEHIND_RIGHT
            || direction == Direction8.BEHIND) {
            return MovementType.SIDEWAYS_JUMP;
        }
        if (direction == Direction8.AHEAD_LEFT || direction == Direction8.AHEAD_RIGHT) {
            return MovementType.DIAGONAL_JUMP;
        }
        if (to != null && to.narrow() && gap > 0.06) {
            return MovementType.NARROW_LANDING;
        }
        if (previousWasJump && gap > 0.06 && gap <= 2.2 && Math.abs(heightDelta) <= 0.5) {
            return MovementType.CONSECUTIVE_JUMP;
        }
        if (gap > 2.8) {
            return MovementType.LONG_JUMP;
        }
        if (gap > 1.6) {
            return MovementType.SPRINT_JUMP;
        }
        if (gap > 0.06 && gap <= 1.2) {
            return MovementType.SHORT_JUMP;
        }
        if (gap <= 0.06) {
            return MovementType.ASCEND;
        }
        return MovementType.NORMAL_JUMP;
    }

    public boolean requiresSprint(
        double gap,
        double heightDelta,
        Platform target,
        MovementProfile profile,
        Direction8 direction
    ) {
        if (target != null && target.narrow()) {
            return false;
        }
        if (gap <= 0.06) {
            return false;
        }
        return gap > profile.maxGap(heightDelta, false) && gap <= profile.maxGap(heightDelta, true);
    }
}

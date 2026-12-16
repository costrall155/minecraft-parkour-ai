package com.parkourai.core.model;

import java.util.Locale;

public enum MovementType {
    NORMAL_JUMP,
    SPRINT_JUMP,
    SHORT_JUMP,
    LONG_JUMP,
    DIAGONAL_JUMP,
    SIDEWAYS_JUMP,
    STAIR_CLIMB,
    ASCEND,
    DESCEND,
    SLAB_NAV,
    NARROW_LANDING,
    CONSECUTIVE_JUMP,
    WAIT_FOR_BLOCK,
    CONTROLLED_STOP,
    RECOVERY;

    public boolean isJump() {
        return this != STAIR_CLIMB
            && this != SLAB_NAV
            && this != WAIT_FOR_BLOCK
            && this != CONTROLLED_STOP
            && this != RECOVERY;
    }

    public boolean requiresSprint() {
        return this == SPRINT_JUMP || this == LONG_JUMP;
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}

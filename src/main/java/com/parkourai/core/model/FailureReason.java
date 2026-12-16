package com.parkourai.core.model;

import java.util.Locale;

public enum FailureReason {
    NONE,
    FELL_SHORT,
    OVERSHOT,
    MISSED_SIDE,
    FELL_OFF_PLATFORM,
    NO_HEADROOM,
    WRONG_TAKEOFF,
    TIMEOUT,
    TELEPORTED,
    WORLD_CHANGED,
    PLAYER_DIED,
    PLAYER_LOST_CONTROL,
    BLOCK_NOT_READY,
    UNKNOWN;

    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    public String explanation() {
        return switch (this) {
            case NONE -> "No failure.";
            case FELL_SHORT -> "The jump fell short of the target platform.";
            case OVERSHOT -> "The jump overshot the target platform.";
            case MISSED_SIDE -> "The jump missed the target platform to the side.";
            case FELL_OFF_PLATFORM -> "The bot landed but moved off the platform edge.";
            case NO_HEADROOM -> "The target has too little headroom for a safe landing.";
            case WRONG_TAKEOFF -> "The takeoff point was too early or too late.";
            case TIMEOUT -> "The attempt took too long and was stopped.";
            case TELEPORTED -> "A teleport was detected. The attempt was excluded from learning.";
            case WORLD_CHANGED -> "The world or player changed. The attempt was excluded from learning.";
            case PLAYER_DIED -> "The player died. The attempt was excluded from learning.";
            case PLAYER_LOST_CONTROL -> "The player lost control state. The attempt was excluded from learning.";
            case BLOCK_NOT_READY -> "The target block did not appear in time.";
            case UNKNOWN -> "The attempt missed for an unknown reason.";
        };
    }

    public static FailureReason fromString(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return UNKNOWN;
        }
    }
}

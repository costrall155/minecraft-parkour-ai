package com.parkourai.core.model;

import java.util.Locale;

public enum Direction8 {
    AHEAD,
    AHEAD_RIGHT,
    RIGHT,
    BEHIND_RIGHT,
    BEHIND,
    BEHIND_LEFT,
    LEFT,
    AHEAD_LEFT;

    public static Direction8 fromAngle(double relativeAngleDegrees) {
        double angle = normalize(relativeAngleDegrees);
        if (angle >= -22.5 && angle < 22.5) {
            return AHEAD;
        }
        if (angle >= 22.5 && angle < 67.5) {
            return AHEAD_RIGHT;
        }
        if (angle >= 67.5 && angle < 112.5) {
            return RIGHT;
        }
        if (angle >= 112.5 && angle < 157.5) {
            return BEHIND_RIGHT;
        }
        if (angle >= 157.5 || angle < -157.5) {
            return BEHIND;
        }
        if (angle >= -157.5 && angle < -112.5) {
            return BEHIND_LEFT;
        }
        if (angle >= -112.5 && angle < -67.5) {
            return LEFT;
        }
        return AHEAD_LEFT;
    }

    public boolean isBehind() {
        return this == BEHIND || this == BEHIND_LEFT || this == BEHIND_RIGHT;
    }

    public boolean isSideways() {
        return this == LEFT || this == RIGHT || this == BEHIND_LEFT || this == BEHIND_RIGHT;
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static double normalize(double angle) {
        angle %= 360.0;
        if (angle >= 180.0) {
            angle -= 360.0;
        }
        if (angle < -180.0) {
            angle += 360.0;
        }
        return angle;
    }
}

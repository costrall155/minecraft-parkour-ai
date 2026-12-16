package com.parkourai.core.model;

import java.util.Locale;

public record StrategyPlan(
    MovementType movementType,
    int takeoffTicks,
    boolean sprint,
    int strafe,
    float aimOffset,
    float pitchOffset,
    double approachSpeed,
    int jumpDelayTicks,
    int waitTicks,
    int version,
    double confidence
) {
    public StrategyPlan {
        if (movementType == null) {
            movementType = MovementType.NORMAL_JUMP;
        }
        takeoffTicks = clampInt(takeoffTicks, -3, 3);
        strafe = clampInt(strafe, -1, 1);
        aimOffset = clampFloat(aimOffset, -8.0f, 8.0f);
        pitchOffset = clampFloat(pitchOffset, -10.0f, 10.0f);
        approachSpeed = clampDouble(approachSpeed, 0.4, 1.0);
        jumpDelayTicks = clampInt(jumpDelayTicks, 0, 10);
        waitTicks = clampInt(waitTicks, 0, 200);
        version = Math.max(1, version);
        confidence = clampDouble(confidence, 0.0, 1.0);
    }

    public static StrategyPlan baseline() {
        return new StrategyPlan(MovementType.NORMAL_JUMP, 0, false, 0, 0.0f, 0.0f, 1.0, 0, 0, 1, 0.5);
    }

    public static StrategyPlan baseline(MovementType type) {
        MovementType safeType = type == null ? MovementType.NORMAL_JUMP : type;
        return new StrategyPlan(safeType, 0, safeType.requiresSprint(), 0, 0.0f, 0.0f, 1.0, 0, 0, 1, 0.5);
    }

    public StrategyPlan withMovementType(MovementType value) {
        return new StrategyPlan(value, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withTakeoffTicks(int value) {
        return new StrategyPlan(movementType, value, sprint, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withSprint(boolean value) {
        return new StrategyPlan(movementType, takeoffTicks, value, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withStrafe(int value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, value, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withAimOffset(float value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, value, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withPitchOffset(float value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, value, approachSpeed, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withApproachSpeed(double value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, value, jumpDelayTicks, waitTicks, version, confidence);
    }

    public StrategyPlan withJumpDelayTicks(int value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, approachSpeed, value, waitTicks, version, confidence);
    }

    public StrategyPlan withWaitTicks(int value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, value, version, confidence);
    }

    public StrategyPlan withVersion(int value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, value, confidence);
    }

    public StrategyPlan withConfidence(double value) {
        return new StrategyPlan(movementType, takeoffTicks, sprint, strafe, aimOffset, pitchOffset, approachSpeed, jumpDelayTicks, waitTicks, version, value);
    }

    public String parameterKey() {
        return movementType.name()
            + "|" + takeoffTicks
            + "|" + sprint
            + "|" + strafe
            + "|" + format(aimOffset)
            + "|" + format(pitchOffset)
            + "|" + format(approachSpeed)
            + "|" + jumpDelayTicks
            + "|" + waitTicks;
    }

    public String encode() {
        return "v2|" + movementType.name()
            + "|" + takeoffTicks
            + "|" + sprint
            + "|" + strafe
            + "|" + format(aimOffset)
            + "|" + format(pitchOffset)
            + "|" + format(approachSpeed)
            + "|" + jumpDelayTicks
            + "|" + waitTicks
            + "|" + version
            + "|" + format(confidence);
    }

    public static StrategyPlan decode(String value) {
        if (value == null || value.isBlank()) {
            return baseline();
        }
        try {
            if (value.startsWith("v2|")) {
                String[] parts = value.split("\\|");
                if (parts.length < 12) {
                    return baseline();
                }
                return new StrategyPlan(
                    MovementType.valueOf(parts[1]),
                    Integer.parseInt(parts[2]),
                    Boolean.parseBoolean(parts[3]),
                    Integer.parseInt(parts[4]),
                    Float.parseFloat(parts[5]),
                    Float.parseFloat(parts[6]),
                    Double.parseDouble(parts[7]),
                    Integer.parseInt(parts[8]),
                    Integer.parseInt(parts[9]),
                    Integer.parseInt(parts[10]),
                    Double.parseDouble(parts[11])
                );
            }
            String[] parts = value.split(",");
            if (parts.length >= 4) {
                return new StrategyPlan(
                    MovementType.NORMAL_JUMP,
                    Integer.parseInt(parts[0].trim()),
                    Boolean.parseBoolean(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()),
                    Float.parseFloat(parts[3].trim()),
                    0.0f,
                    1.0,
                    0,
                    0,
                    1,
                    0.5
                );
            }
        } catch (RuntimeException ex) {
            return baseline();
        }
        return baseline();
    }

    public String describe() {
        StringBuilder text = new StringBuilder(movementType.label());
        text.append(" t").append(takeoffTicks);
        if (sprint) {
            text.append(" sprint");
        }
        if (strafe != 0) {
            text.append(" strafe").append(strafe);
        }
        text.append(" aim").append(format(aimOffset));
        text.append(" spd").append(format(approachSpeed));
        return text.toString();
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

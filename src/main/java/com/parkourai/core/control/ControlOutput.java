package com.parkourai.core.control;

public record ControlOutput(
    boolean forward,
    boolean backward,
    boolean left,
    boolean right,
    boolean jump,
    boolean sprint,
    boolean sneak,
    float yawDelta,
    float pitchDelta,
    boolean stop,
    boolean waiting,
    boolean recovering,
    boolean aligned,
    String note
) {
    public static ControlOutput idle(String note) {
        return new ControlOutput(
            false, false, false, false, false, false, false,
            0.0f, 0.0f, true, false, false, false, note
        );
    }

    public boolean hasMovement() {
        return forward || backward || left || right;
    }

    public boolean anyInput() {
        return hasMovement() || jump || sprint || sneak;
    }
}

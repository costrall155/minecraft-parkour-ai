package com.parkourai.core.control;

public record CameraOutput(
    float yawDelta,
    float pitchDelta,
    boolean turning,
    boolean settled
) {
    public static CameraOutput none() {
        return new CameraOutput(0.0f, 0.0f, false, true);
    }
}

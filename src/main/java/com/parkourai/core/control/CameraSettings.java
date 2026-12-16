package com.parkourai.core.control;

public record CameraSettings(
    double sensitivity,
    double maxTurnSpeed,
    double acceleration,
    double deceleration,
    double correctionGain,
    double noiseAmplitude,
    boolean predictiveAim
) {
    public CameraSettings {
        sensitivity = clamp(sensitivity, 0.4, 2.0);
        maxTurnSpeed = clamp(maxTurnSpeed, 2.0, 20.0);
        acceleration = clamp(acceleration, 0.2, 6.0);
        deceleration = clamp(deceleration, 0.4, 8.0);
        correctionGain = clamp(correctionGain, 0.05, 0.6);
        noiseAmplitude = clamp(noiseAmplitude, 0.0, 0.6);
    }

    public static CameraSettings balanced() {
        return new CameraSettings(1.0, 9.0, 1.2, 2.0, 0.22, 0.12, true);
    }

    public CameraSettings withMaxTurnSpeed(double value) {
        return new CameraSettings(sensitivity, value, acceleration, deceleration, correctionGain, noiseAmplitude, predictiveAim);
    }

    public CameraSettings withSensitivity(double value) {
        return new CameraSettings(value, maxTurnSpeed, acceleration, deceleration, correctionGain, noiseAmplitude, predictiveAim);
    }

    public CameraSettings withPredictiveAim(boolean value) {
        return new CameraSettings(sensitivity, maxTurnSpeed, acceleration, deceleration, correctionGain, noiseAmplitude, value);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

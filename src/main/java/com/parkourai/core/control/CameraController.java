package com.parkourai.core.control;

import com.parkourai.core.model.MovementProfile;

public final class CameraController {
    private final CameraSettings settings;
    private double yawVelocity;
    private double pitchVelocity;
    private double noisePhase;
    private long ticks;

    public CameraController(CameraSettings settings) {
        this.settings = settings == null ? CameraSettings.balanced() : settings;
    }

    public CameraSettings settings() {
        return settings;
    }

    public double yawVelocity() {
        return yawVelocity;
    }

    public double pitchVelocity() {
        return pitchVelocity;
    }

    public long ticks() {
        return ticks;
    }

    public void reset() {
        yawVelocity = 0.0;
        pitchVelocity = 0.0;
        noisePhase = 0.0;
        ticks = 0L;
    }

    public CameraOutput update(
        float currentYaw,
        float currentPitch,
        float desiredYaw,
        float desiredPitch,
        boolean airborne,
        boolean allowLargeTurn,
        MovementProfile profile,
        long tick
    ) {
        MovementProfile safeProfile = profile == null ? MovementProfile.BALANCED : profile;
        double maxTurn = Math.min(settings.maxTurnSpeed(), safeProfile.maxTurnSpeed()) * settings.sensitivity();
        double acceleration = Math.min(settings.acceleration(), safeProfile.turnAcceleration());
        double deceleration = Math.min(settings.deceleration(), safeProfile.turnDeceleration());

        double yawError = wrapDegrees(desiredYaw - currentYaw);
        double pitchError = desiredPitch - currentPitch;

        if (airborne) {
            double airCap = Math.min(2.6, maxTurn * 0.45);
            if (!allowLargeTurn && Math.abs(yawError) > 42.0) {
                // Defer most of a large turn until the bot is on the ground.
                yawError = Math.signum(yawError) * 42.0;
            }
            maxTurn = Math.min(maxTurn, airCap);
        }

        double distanceFactor = clamp(Math.abs(yawError) / 50.0, 0.2, 1.0);
        double desiredYawVelocity = clamp(yawError * settings.correctionGain(), -maxTurn, maxTurn);
        desiredYawVelocity *= distanceFactor;
        double nextYawVelocity = approach(yawVelocity, desiredYawVelocity, acceleration, deceleration);
        double yawDelta = clamp(nextYawVelocity, -maxTurn, maxTurn);
        if (Math.abs(yawError) < 0.6 && Math.abs(yawDelta) < 0.25) {
            yawDelta = yawError;
        }
        yawVelocity = yawDelta;

        double maxPitch = Math.min(maxTurn * 0.6, 6.0);
        double desiredPitchVelocity = clamp(pitchError * settings.correctionGain() * 0.8, -maxPitch, maxPitch);
        double nextPitchVelocity = approach(pitchVelocity, desiredPitchVelocity, acceleration, deceleration);
        double pitchDelta = clamp(nextPitchVelocity, -maxPitch, maxPitch);
        if (Math.abs(pitchError) < 0.5 && Math.abs(pitchDelta) < 0.25) {
            pitchDelta = pitchError;
        }
        pitchVelocity = pitchDelta;

        noisePhase += 0.07;
        if (!airborne && Math.abs(yawError) < 12.0 && settings.noiseAmplitude() > 0.0) {
            double natural = Math.sin(noisePhase) * settings.noiseAmplitude()
                * (0.5 + safeProfile.riskTolerance() * 0.5);
            if (Math.abs(yawDelta) > 0.1 || Math.abs(yawError) < 3.0) {
                yawDelta += natural;
            }
        }

        float outYaw = (float) yawDelta;
        float outPitch = (float) pitchDelta;
        boolean turning = Math.abs(outYaw) > 0.05 || Math.abs(outPitch) > 0.05;
        boolean settled = Math.abs(yawError) < 1.2
            && Math.abs(outYaw) < 0.3
            && Math.abs(pitchError) < 2.0;
        ticks = tick;
        return new CameraOutput(outYaw, outPitch, turning, settled);
    }

    public static float wrapDegrees(float angle) {
        float value = angle % 360.0f;
        if (value >= 180.0f) {
            value -= 360.0f;
        }
        if (value < -180.0f) {
            value += 360.0f;
        }
        return value;
    }

    public static float wrapDegrees(double angle) {
        return wrapDegrees((float) angle);
    }

    public static double approach(double current, double target, double acceleration, double deceleration) {
        double diff = target - current;
        if (Math.abs(diff) < 1e-9) {
            return target;
        }
        boolean slowing = Math.abs(target) < Math.abs(current)
            || (Math.signum(target) != 0.0 && Math.signum(current) != 0.0 && Math.signum(target) != Math.signum(current));
        double rate = slowing ? deceleration : acceleration;
        if (Math.abs(diff) <= rate) {
            return target;
        }
        return current + Math.signum(diff) * rate;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

package com.parkourai.core.control;

import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TargetCandidate;

public final class MovementController {
    private static final double EYE_HEIGHT = 1.62;
    private static final double ALIGNED_DEGREES = 12.0;

    private String lastNote = "idle";

    public String lastNote() {
        return lastNote;
    }

    public void reset() {
        lastNote = "idle";
    }

    public ControlOutput compute(
        PlayerState state,
        Platform current,
        TargetCandidate target,
        StrategyPlan plan,
        MovementProfile profile,
        CameraController camera,
        long tick,
        int ticksSinceLanding,
        boolean jumpIssued,
        boolean waitingForBlock,
        boolean targetAvailable,
        boolean prepareNext,
        TargetCandidate nextTarget
    ) {
        if (state == null || !state.controllable()) {
            lastNote = "player not controllable";
            return ControlOutput.idle(lastNote);
        }
        MovementProfile safeProfile = profile == null ? MovementProfile.BALANCED : profile;
        StrategyPlan safePlan = plan == null ? StrategyPlan.baseline() : plan;
        CameraController safeCamera = camera == null ? new CameraController(CameraSettings.balanced()) : camera;

        if (waitingForBlock || !targetAvailable || target == null || target.platform() == null) {
            TargetCandidate aim = nextTarget != null ? nextTarget : target;
            CameraOutput cam = aimCamera(
                state, aim, safePlan, safeProfile, safeCamera, tick, false, true
            );
            lastNote = waitingForBlock ? "waiting for block" : "no target";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, waitingForBlock, false, false, lastNote
            );
        }

        boolean airborne = !state.onGround();
        double landingX = target.landingPoint().x();
        double landingZ = target.landingPoint().z();
        double horizontalDistance = Math.hypot(landingX - state.x(), landingZ - state.z());
        float desiredYaw = desiredYaw(state.x(), state.z(), landingX, landingZ) + safePlan.aimOffset();
        float desiredPitch = desiredPitch(state.y(), target.targetY(), horizontalDistance) + safePlan.pitchOffset();
        float yawError = CameraController.wrapDegrees(desiredYaw - state.yaw());
        boolean aligned = Math.abs(yawError) <= ALIGNED_DEGREES;

        if (airborne && prepareNext && nextTarget != null && nextTarget.platform() != null) {
            double nextX = nextTarget.landingPoint().x();
            double nextZ = nextTarget.landingPoint().z();
            double nextDistance = Math.hypot(nextX - state.x(), nextZ - state.z());
            float nextYaw = desiredYaw(state.x(), state.z(), nextX, nextZ) + safePlan.aimOffset();
            float nextPitch = desiredPitch(state.y(), nextTarget.targetY(), nextDistance) + safePlan.pitchOffset();
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), nextYaw, nextPitch, true, true, safeProfile, tick
            );
            lastNote = "preparing next target in air";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, false, false, aligned, lastNote
            );
        }

        if (airborne) {
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), desiredYaw, desiredPitch, true, false, safeProfile, tick
            );
            boolean holdForward = Math.abs(yawError) <= 25.0;
            lastNote = holdForward ? "airborne" : "airborne correction";
            return new ControlOutput(
                holdForward, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), !holdForward, false, false, aligned, lastNote
            );
        }

        if (current == null) {
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), desiredYaw, desiredPitch, false, true, safeProfile, tick
            );
            lastNote = "no current platform";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, false, false, aligned, lastNote
            );
        }

        MovementType type = safePlan.movementType();
        if (type == MovementType.WAIT_FOR_BLOCK) {
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), desiredYaw, desiredPitch, false, true, safeProfile, tick
            );
            lastNote = "waiting for block";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, true, false, aligned, lastNote
            );
        }
        if (type == MovementType.CONTROLLED_STOP || type == MovementType.RECOVERY) {
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), desiredYaw, desiredPitch, false, true, safeProfile, tick
            );
            lastNote = type == MovementType.RECOVERY ? "recovering" : "controlled stop";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, false, true, aligned, lastNote
            );
        }

        if (ticksSinceLanding < safePlan.jumpDelayTicks()) {
            CameraOutput cam = safeCamera.update(
                state.yaw(), state.pitch(), desiredYaw, desiredPitch, false, true, safeProfile, tick
            );
            lastNote = "jump delay";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, false, true, aligned, lastNote
            );
        }

        CameraOutput cam = safeCamera.update(
            state.yaw(), state.pitch(), desiredYaw, desiredPitch, false, true, safeProfile, tick
        );
        double edgeDistance = current.edgeDistance(state.x(), state.z());
        double gap = target.gap();
        double heightDelta = target.heightDelta();

        if (!aligned) {
            lastNote = "turning to target";
            return new ControlOutput(
                false, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), true, false, false, false, lastNote
            );
        }

        if (gap <= 0.06) {
            boolean needsJump = heightDelta > 0.65;
            boolean stepDown = heightDelta < -0.65;
            boolean forward = true;
            boolean jump = needsJump && !jumpIssued;
            lastNote = needsJump ? "step up jump" : (stepDown ? "step down" : "step");
            return new ControlOutput(
                forward, false, false, false, jump, false, false,
                cam.yawDelta(), cam.pitchDelta(), false, false, false, true, lastNote
            );
        }

        boolean sprintNeeded = SprintPolicy.shouldSprint(
            type, gap, heightDelta, target.platform(), current, safeProfile, edgeDistance, true, true
        ) || gap > safeProfile.maxGap(heightDelta, false) + 0.05;
        boolean sprint = sprintNeeded
            && !target.platform().narrow()
            && !current.narrow()
            && !(safePlan.approachSpeed() < 0.75 && edgeDistance < 0.6);
        if (safePlan.sprint() && !target.platform().narrow() && !current.narrow() && gap > 0.06) {
            sprint = true;
        }

        Point2 takeoff = target.takeoffPoint();
        double distanceToTakeoff = Math.hypot(takeoff.x() - state.x(), takeoff.z() - state.z());
        double jumpEdge = clamp(0.35 - safePlan.takeoffTicks() * 0.08, 0.05, 0.65);
        boolean atJumpEdge = edgeDistance <= jumpEdge || distanceToTakeoff <= 0.22;

        if (jumpIssued) {
            lastNote = "jump issued";
            return new ControlOutput(
                true, false, false, false, false, false, false,
                cam.yawDelta(), cam.pitchDelta(), false, false, false, true, lastNote
            );
        }

        if (!atJumpEdge) {
            boolean strafeLeft = safePlan.strafe() < 0;
            boolean strafeRight = safePlan.strafe() > 0;
            lastNote = sprint ? "sprint approach" : "approach";
            return new ControlOutput(
                true, false, strafeLeft, strafeRight, false, sprint, false,
                cam.yawDelta(), cam.pitchDelta(), false, false, false, true, lastNote
            );
        }

        lastNote = sprint ? "sprint jump" : "jump";
        return new ControlOutput(
            true, false, false, false, true, sprint, false,
            cam.yawDelta(), cam.pitchDelta(), false, false, false, true, lastNote
        );
    }

    private CameraOutput aimCamera(
        PlayerState state,
        TargetCandidate aim,
        StrategyPlan plan,
        MovementProfile profile,
        CameraController camera,
        long tick,
        boolean airborne,
        boolean allowLargeTurn
    ) {
        if (aim == null || aim.platform() == null) {
            return camera.update(
                state.yaw(), state.pitch(), state.yaw(), state.pitch(),
                airborne, allowLargeTurn, profile, tick
            );
        }
        double aimX = aim.landingPoint().x();
        double aimZ = aim.landingPoint().z();
        double distance = Math.hypot(aimX - state.x(), aimZ - state.z());
        float yaw = desiredYaw(state.x(), state.z(), aimX, aimZ) + plan.aimOffset();
        float pitch = desiredPitch(state.y(), aim.targetY(), distance) + plan.pitchOffset();
        return camera.update(
            state.yaw(), state.pitch(), yaw, pitch, airborne, allowLargeTurn, profile, tick
        );
    }

    public static float desiredYaw(double fromX, double fromZ, double toX, double toZ) {
        return (float) Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ));
    }

    public static float desiredPitch(double fromY, double targetY, double horizontalDistance) {
        double eyeY = fromY + EYE_HEIGHT;
        double pitch = Math.toDegrees(Math.atan2(eyeY - targetY, Math.max(0.5, horizontalDistance)));
        return (float) clamp(pitch, -70.0, 70.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}

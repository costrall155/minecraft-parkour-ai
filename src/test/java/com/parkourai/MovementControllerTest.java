package com.parkourai;

import com.parkourai.core.control.CameraController;
import com.parkourai.core.control.CameraSettings;
import com.parkourai.core.control.ControlOutput;
import com.parkourai.core.control.MovementController;
import com.parkourai.core.control.PlayerState;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TargetCandidate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MovementControllerTest {
    private final MovementController movement = new MovementController();

    private static PlayerState state(double x, double y, double z, float yaw, boolean onGround) {
        return new PlayerState(
            x, y, z, yaw, 0.0f, onGround, false, 0.0, 0.2,
            false, false, false, false, false
        );
    }

    private ControlOutput compute(
        PlayerState state,
        Platform current,
        TargetCandidate target,
        StrategyPlan plan,
        CameraController camera,
        long tick,
        int ticksSinceLanding,
        boolean jumpIssued,
        boolean waiting,
        boolean targetAvailable,
        boolean prepareNext,
        TargetCandidate nextTarget
    ) {
        return movement.compute(
            state, current, target, plan, MovementProfile.BALANCED, camera,
            tick, ticksSinceLanding, jumpIssued, waiting, targetAvailable, prepareNext, nextTarget
        );
    }

    @Test
    void sprintIsUsedOnlyWhenNeeded() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform targetPlatform = TestFixtures.block(0, 4, 2, 2);
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(1.0, 1.8)
        );
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        ControlOutput output = compute(
            state(1.0, 1.0, 1.0, 0.0f, true), current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(output.sprint()).isTrue();
        assertThat(output.forward()).isTrue();
        assertThat(output.jump()).isFalse();

        Platform shortPlatform = TestFixtures.block(0, 3, 2, 2);
        TargetCandidate shortTarget = TestFixtures.candidate(
            shortPlatform, 1.0, 0.0, Direction8.AHEAD, MovementType.SHORT_JUMP, new Point2(1.0, 1.8)
        );
        ControlOutput shortOutput = compute(
            state(1.0, 1.0, 1.0, 0.0f, true), current, shortTarget,
            StrategyPlan.baseline(MovementType.SHORT_JUMP),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(shortOutput.sprint()).isFalse();
    }

    @Test
    void sprintIsReleasedForNarrowPlatforms() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform narrow = TestFixtures.narrow(1, 0, 4);
        TargetCandidate target = TestFixtures.candidate(
            narrow, 2.0, 0.0, Direction8.AHEAD, MovementType.NARROW_LANDING, new Point2(1.0, 1.8)
        );
        ControlOutput output = compute(
            state(1.0, 1.0, 1.0, 0.0f, true), current, target,
            StrategyPlan.baseline(MovementType.NARROW_LANDING).withSprint(true),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(output.sprint()).isFalse();

        Platform narrowStart = TestFixtures.narrow(0, 0, 0);
        Platform wideTarget = TestFixtures.block(0, 3, 2, 2);
        TargetCandidate fromNarrow = TestFixtures.candidate(
            wideTarget, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(0.5, 0.8)
        );
        ControlOutput fromNarrowOutput = compute(
            state(0.5, 1.0, 0.5, 0.0f, true), narrowStart, fromNarrow,
            StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(fromNarrowOutput.sprint()).isFalse();
    }

    @Test
    void jumpsOnlyWhenAlignedAndAtTheEdge() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform targetPlatform = TestFixtures.block(0, 4, 2, 2);
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(1.0, 1.8)
        );
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);

        ControlOutput misaligned = compute(
            state(1.0, 1.0, 1.0, 90.0f, true), current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(misaligned.forward()).isFalse();
        assertThat(misaligned.jump()).isFalse();
        assertThat(misaligned.yawDelta()).isLessThan(0.0f);

        ControlOutput approaching = compute(
            state(1.0, 1.0, 1.0, 0.0f, true), current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(approaching.forward()).isTrue();
        assertThat(approaching.jump()).isFalse();

        ControlOutput atEdge = compute(
            state(1.0, 1.0, 1.85, 0.0f, true), current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(atEdge.forward()).isTrue();
        assertThat(atEdge.jump()).isTrue();
        assertThat(atEdge.sprint()).isTrue();
    }

    @Test
    void takeoffTicksChangeJumpTiming() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform targetPlatform = TestFixtures.block(0, 4, 2, 2);
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(1.0, 1.8)
        );
        PlayerState nearEdge = state(1.0, 1.0, 1.55, 0.0f, true);
        ControlOutput normal = compute(
            nearEdge, current, target, StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(normal.jump()).isFalse();
        ControlOutput early = compute(
            nearEdge, current, target,
            StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true).withTakeoffTicks(-2),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(early.jump()).isTrue();
    }

    @Test
    void handlesStairsSlabsAndStepUp() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform stair = TestFixtures.block(0, 0, 2, 2, 2, com.parkourai.core.model.BlockKind.STAIR);
        TargetCandidate stairTarget = TestFixtures.candidate(
            stair, 0.0, 0.0, Direction8.AHEAD, MovementType.STAIR_CLIMB, new Point2(1.0, 1.8)
        );
        ControlOutput stairOutput = compute(
            state(1.0, 1.0, 1.8, 0.0f, true), current, stairTarget,
            StrategyPlan.baseline(MovementType.STAIR_CLIMB),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(stairOutput.forward()).isTrue();
        assertThat(stairOutput.jump()).isFalse();
        assertThat(stairOutput.sprint()).isFalse();

        Platform slab = TestFixtures.block(2, 0, 0, 2, 2, com.parkourai.core.model.BlockKind.SLAB);
        TargetCandidate slabTarget = TestFixtures.candidate(
            slab, 0.0, -0.5, Direction8.LEFT, MovementType.SLAB_NAV, new Point2(1.8, 1.0)
        );
        ControlOutput slabOutput = compute(
            state(1.8, 1.0, 1.0, -90.0f, true), current, slabTarget,
            StrategyPlan.baseline(MovementType.SLAB_NAV),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(slabOutput.forward()).isTrue();
        assertThat(slabOutput.jump()).isFalse();
        assertThat(slabOutput.sprint()).isFalse();

        Platform upper = TestFixtures.block(0, 1, 2, 2);
        TargetCandidate upperTarget = TestFixtures.candidate(
            upper, 0.0, 1.0, Direction8.AHEAD, MovementType.ASCEND, new Point2(1.0, 1.8)
        );
        ControlOutput upperOutput = compute(
            state(1.0, 1.0, 1.8, 0.0f, true), current, upperTarget,
            StrategyPlan.baseline(MovementType.ASCEND),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(upperOutput.forward()).isTrue();
        assertThat(upperOutput.jump()).isTrue();
    }

    @Test
    void waitingStoppingAndRecoveryReleaseAllInputs() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform targetPlatform = TestFixtures.block(0, 4, 2, 2);
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(1.0, 1.8)
        );
        PlayerState player = state(1.0, 1.0, 1.0, 0.0f, true);

        ControlOutput waiting = compute(
            player, current, target, StrategyPlan.baseline(MovementType.SPRINT_JUMP),
            new CameraController(CameraSettings.balanced()), 1, 100, false, true, true, false, null
        );
        assertThat(waiting.anyInput()).isFalse();
        assertThat(waiting.waiting()).isTrue();
        assertThat(waiting.stop()).isTrue();

        ControlOutput stopping = compute(
            player, current, target, StrategyPlan.baseline(MovementType.CONTROLLED_STOP),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(stopping.anyInput()).isFalse();
        assertThat(stopping.stop()).isTrue();

        ControlOutput recovery = compute(
            player, current, target, StrategyPlan.baseline(MovementType.RECOVERY),
            new CameraController(CameraSettings.balanced()), 1, 100, false, false, true, false, null
        );
        assertThat(recovery.anyInput()).isFalse();
        assertThat(recovery.recovering()).isTrue();

        ControlOutput delay = compute(
            player, current, target, StrategyPlan.baseline(MovementType.SPRINT_JUMP).withJumpDelayTicks(3),
            new CameraController(CameraSettings.balanced()), 1, 1, false, false, true, false, null
        );
        assertThat(delay.anyInput()).isFalse();
        assertThat(delay.recovering()).isTrue();
    }

    @Test
    void airborneMovementKeepsDirectionAndPreparesNextTarget() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform targetPlatform = TestFixtures.block(0, 4, 2, 2);
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.SPRINT_JUMP, new Point2(1.0, 1.8)
        );
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        PlayerState airborne = state(1.0, 1.5, 3.0, 0.0f, false);

        ControlOutput keep = compute(
            airborne, current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, true, false, true, false, null
        );
        assertThat(keep.forward()).isTrue();
        assertThat(keep.sprint()).isFalse();
        assertThat(keep.jump()).isFalse();

        Platform nextPlatform = TestFixtures.block(4, 8, 2, 2);
        TargetCandidate next = TestFixtures.candidate(
            nextPlatform, 2.0, 0.0, Direction8.AHEAD_RIGHT, MovementType.DIAGONAL_JUMP, new Point2(1.0, 1.8)
        );
        ControlOutput prepare = compute(
            airborne, current, target, plan,
            new CameraController(CameraSettings.balanced()), 1, 100, true, false, true, true, next
        );
        assertThat(prepare.forward()).isFalse();
        assertThat(prepare.sprint()).isFalse();
        assertThat(prepare.jump()).isFalse();
        assertThat(prepare.yawDelta()).isLessThan(0.0f);
        assertThat(Math.abs(prepare.yawDelta())).isLessThanOrEqualTo(2.6f);
    }
}

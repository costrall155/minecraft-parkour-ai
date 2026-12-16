package com.parkourai;

import com.parkourai.core.control.CameraController;
import com.parkourai.core.control.CameraOutput;
import com.parkourai.core.control.CameraSettings;
import com.parkourai.core.model.MovementProfile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CameraControllerTest {
    @Test
    void turnAcceleratesAndNeverJumpsInstantly() {
        CameraController camera = new CameraController(CameraSettings.balanced());
        CameraOutput first = camera.update(0.0f, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, 1);
        CameraOutput second = camera.update(1.2f, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, 2);
        assertThat(first.yawDelta()).isGreaterThan(0.0f);
        assertThat(first.yawDelta()).isLessThan(5.0f);
        assertThat(second.yawDelta()).isGreaterThan(first.yawDelta());
        assertThat(second.yawDelta()).isLessThanOrEqualTo(9.0f);
    }

    @Test
    void turnDeceleratesNearTarget() {
        assertThat(CameraController.approach(0.0, 5.0, 1.0, 2.0)).isEqualTo(1.0);
        assertThat(CameraController.approach(5.0, 0.0, 1.0, 2.0)).isEqualTo(3.0);

        CameraController camera = new CameraController(CameraSettings.balanced());
        CameraOutput first = camera.update(0.0f, 0.0f, 5.0f, 0.0f, false, true, MovementProfile.BALANCED, 1);
        CameraOutput second = camera.update(0.22f, 0.0f, 5.0f, 0.0f, false, true, MovementProfile.BALANCED, 2);
        assertThat(second.yawDelta()).isLessThanOrEqualTo(first.yawDelta());
    }

    @Test
    void variableSpeedDependsOnAngularDistance() {
        CameraController small = new CameraController(CameraSettings.balanced());
        CameraController large = new CameraController(CameraSettings.balanced());
        CameraOutput smallTurn = small.update(0.0f, 0.0f, 10.0f, 0.0f, false, true, MovementProfile.BALANCED, 1);
        CameraOutput largeTurn = large.update(0.0f, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, 1);
        assertThat(largeTurn.yawDelta()).isGreaterThan(smallTurn.yawDelta());
    }

    @Test
    void noLargeTurnDuringJump() {
        CameraController camera = new CameraController(CameraSettings.balanced());
        float yaw = 0.0f;
        float total = 0.0f;
        for (int tick = 1; tick <= 10; tick++) {
            CameraOutput output = camera.update(
                yaw, 0.0f, 180.0f, 0.0f, true, false, MovementProfile.BALANCED, tick
            );
            assertThat(Math.abs(output.yawDelta())).isLessThanOrEqualTo(2.6f);
            yaw += output.yawDelta();
            total += output.yawDelta();
        }
        assertThat(Math.abs(total)).isLessThan(45.0f);
        assertThat(Math.abs(yaw)).isLessThan(45.0f);
    }

    @Test
    void airTurnStaysSmoothEvenWhenAllowed() {
        CameraController camera = new CameraController(CameraSettings.balanced());
        CameraOutput output = camera.update(0.0f, 0.0f, 60.0f, 0.0f, true, true, MovementProfile.BALANCED, 1);
        assertThat(Math.abs(output.yawDelta())).isLessThanOrEqualTo(2.6f);
        assertThat(Math.abs(output.yawDelta())).isGreaterThan(0.0f);
    }

    @Test
    void sensitivityAndMaxTurnSpeedAreConfigurable() {
        CameraSettings slow = CameraSettings.balanced().withSensitivity(0.5);
        CameraSettings fast = CameraSettings.balanced().withSensitivity(2.0);
        CameraController slowCamera = new CameraController(slow);
        CameraController fastCamera = new CameraController(fast);
        float slowYaw = 0.0f;
        float fastYaw = 0.0f;
        for (int tick = 1; tick <= 12; tick++) {
            slowYaw += slowCamera.update(slowYaw, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, tick).yawDelta();
            fastYaw += fastCamera.update(fastYaw, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, tick).yawDelta();
        }
        assertThat(fastYaw).isGreaterThan(slowYaw);

        CameraController limited = new CameraController(CameraSettings.balanced().withMaxTurnSpeed(3.0));
        float yaw = 0.0f;
        for (int tick = 1; tick <= 20; tick++) {
            CameraOutput output = limited.update(yaw, 0.0f, 90.0f, 0.0f, false, true, MovementProfile.BALANCED, tick);
            assertThat(Math.abs(output.yawDelta())).isLessThanOrEqualTo(3.0f);
            yaw += output.yawDelta();
        }
    }

    @Test
    void settledCameraHasOnlySmallNaturalCorrections() {
        CameraController camera = new CameraController(CameraSettings.balanced());
        float yaw = 0.0f;
        for (int tick = 1; tick <= 120; tick++) {
            CameraOutput output = camera.update(yaw, 0.0f, 0.0f, 0.0f, false, true, MovementProfile.BALANCED, tick);
            assertThat(Math.abs(output.yawDelta())).isLessThan(0.2f);
            yaw += output.yawDelta();
        }
        CameraOutput finalOutput = camera.update(yaw, 0.0f, 0.0f, 0.0f, false, true, MovementProfile.BALANCED, 121);
        assertThat(finalOutput.settled()).isTrue();
        assertThat(Math.abs(yaw)).isLessThan(1.0f);
    }
}

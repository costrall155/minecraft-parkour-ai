package com.parkourai;

import com.parkourai.core.control.AttemptTracker;
import com.parkourai.core.control.TeleportDetector;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TargetCandidate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptTrackerTest {
    private static AttemptTracker tracker(Platform start, Platform targetPlatform) {
        TargetCandidate target = TestFixtures.candidate(
            targetPlatform, 2.0, 0.0, Direction8.AHEAD, MovementType.NORMAL_JUMP, new Point2(1.0, 1.8)
        );
        return new AttemptTracker(
            start, target, StrategyPlan.baseline(), new Point3(1.0, 1.0, 1.0), 0
        );
    }

    @Test
    void detectsLandingAndLandingAccuracy() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        AttemptTracker tracker = tracker(start, target);
        tracker.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.3, 5);
        tracker.update(new Point3(1.0, 1.0, 4.1), true, 0.1, 12);
        assertThat(tracker.isLanded()).isTrue();
        assertThat(tracker.isFallen()).isFalse();
        AttemptMetrics metrics = tracker.metrics(AttemptOutcome.SUCCESS, FailureReason.NONE);
        assertThat(metrics.landingAccuracy()).isBetween(0.05, 0.2);
        assertThat(metrics.clean()).isTrue();

        AttemptTracker center = tracker(start, target);
        center.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.3, 5);
        center.update(new Point3(1.0, 1.0, 5.0), true, 0.1, 12);
        assertThat(center.metrics(AttemptOutcome.SUCCESS, FailureReason.NONE).landingAccuracy())
            .isEqualTo(1.0);
    }

    @Test
    void classifiesShortJump() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        AttemptTracker tracker = tracker(start, target);
        tracker.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.25, 5);
        tracker.update(new Point3(1.0, 0.8, 2.5), false, 0.2, 7);
        tracker.update(new Point3(1.0, 0.4, 3.2), false, 0.2, 10);
        tracker.update(new Point3(1.0, -2.5, 3.5), false, 0.1, 20);
        assertThat(tracker.isFallen()).isTrue();
        assertThat(tracker.isLanded()).isFalse();
        assertThat(tracker.classifyFailure()).isEqualTo(FailureReason.FELL_SHORT);
        AttemptMetrics metrics = tracker.metrics(AttemptOutcome.FAILURE, FailureReason.FELL_SHORT);
        assertThat(metrics.shortfall()).isGreaterThan(0.15);
        assertThat(metrics.overshoot()).isLessThanOrEqualTo(0.15);
    }

    @Test
    void classifiesOvershoot() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        AttemptTracker tracker = tracker(start, target);
        tracker.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.45, 5);
        tracker.update(new Point3(1.0, 0.8, 7.5), false, 0.4, 12);
        tracker.update(new Point3(1.0, -2.5, 7.5), false, 0.2, 20);
        assertThat(tracker.isFallen()).isTrue();
        assertThat(tracker.classifyFailure()).isEqualTo(FailureReason.OVERSHOT);
        AttemptMetrics metrics = tracker.metrics(AttemptOutcome.FAILURE, FailureReason.OVERSHOT);
        assertThat(metrics.overshoot()).isGreaterThan(0.15);
    }

    @Test
    void classifiesSideMiss() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        AttemptTracker tracker = tracker(start, target);
        tracker.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.3, 5);
        tracker.update(new Point3(4.5, 0.8, 5.5), false, 0.3, 12);
        tracker.update(new Point3(4.5, -2.5, 5.5), false, 0.2, 20);
        assertThat(tracker.isFallen()).isTrue();
        assertThat(tracker.classifyFailure()).isEqualTo(FailureReason.MISSED_SIDE);
        AttemptMetrics metrics = tracker.metrics(AttemptOutcome.FAILURE, FailureReason.MISSED_SIDE);
        assertThat(metrics.lateralError()).isGreaterThan(1.0);
    }

    @Test
    void detectsTimeoutAndWrongTakeoff() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        AttemptTracker tracker = tracker(start, target);
        for (int tick = 1; tick <= 20; tick++) {
            tracker.update(new Point3(1.0, 1.0, 1.0), true, 0.0, tick);
        }
        assertThat(tracker.isTimedOut(10)).isTrue();
        assertThat(tracker.hasTakeoff()).isFalse();
        assertThat(tracker.classifyFailure()).isEqualTo(FailureReason.WRONG_TAKEOFF);
    }

    @Test
    void reportsNoHeadroomFailure() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform blocked = new Platform(List.of(TestFixtures.blockedCell(1, 0, 4)));
        AttemptTracker tracker = tracker(start, blocked);
        tracker.markTakeoff(new Point3(1.0, 1.0, 2.0), 0.3, 5);
        tracker.update(new Point3(1.0, -2.5, 4.5), false, 0.1, 20);
        assertThat(tracker.classifyFailure()).isEqualTo(FailureReason.NO_HEADROOM);
    }

    @Test
    void teleportDetectorFlagsLargeMovesAndResets() {
        TeleportDetector detector = new TeleportDetector(8.0);
        assertThat(detector.isTeleport(new Point3(0.0, 0.0, 0.0))).isFalse();
        assertThat(detector.isTeleport(new Point3(1.0, 0.0, 0.0))).isFalse();
        assertThat(detector.isTeleport(new Point3(20.0, 0.0, 0.0))).isTrue();
        detector.reset();
        assertThat(detector.isTeleport(new Point3(20.0, 0.0, 0.0))).isFalse();
    }
}

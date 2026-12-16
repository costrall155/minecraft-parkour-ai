package com.parkourai.core.learning;

import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.StrategyPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LearningEngine {
    public Adjustment adjust(
        StrategyPlan previous,
        AttemptMetrics metrics,
        AttemptOutcome outcome,
        ObstacleContext context,
        MovementProfile profile
    ) {
        StrategyPlan safePrevious = previous == null ? StrategyPlan.baseline() : previous;
        AttemptMetrics safeMetrics = metrics == null
            ? new AttemptMetrics(0, 0, 0, 0, 0, true)
            : metrics;
        AttemptOutcome safeOutcome = outcome == null ? AttemptOutcome.FAILURE : outcome;

        if (safeOutcome == AttemptOutcome.INVALID) {
            return new Adjustment(
                safePrevious,
                "Attempt excluded from learning because the world or player state changed.",
                "None (invalid attempt)",
                false,
                0.0,
                false
            );
        }

        if (safeOutcome == AttemptOutcome.SUCCESS) {
            StrategyPlan kept = safePrevious.withConfidence(Math.min(1.0, safePrevious.confidence() + 0.08));
            String explanation = "Landed on the selected platform." + accuracyNote(safeMetrics);
            return new Adjustment(
                kept,
                explanation,
                "Keep strategy; confidence increased.",
                !kept.parameterKey().equals(safePrevious.parameterKey()),
                0.0,
                true
            );
        }

        FailureReason reason = safeMetrics.failureReason() == FailureReason.NONE
            ? inferFailure(safeMetrics)
            : safeMetrics.failureReason();
        StrategyPlan adjusted = adjustForFailure(safePrevious, safeMetrics, reason);
        adjusted = ensureDifferent(safePrevious, adjusted, reason);
        adjusted = adjusted.withVersion(safePrevious.version() + 1)
            .withConfidence(Math.max(0.05, safePrevious.confidence() * 0.85));

        String change = reason == FailureReason.NO_HEADROOM
            ? "choose another route (target has too little headroom)"
            : describeChanges(safePrevious, adjusted);
        String explanation = reason.explanation() + " Next: " + change + ".";
        return new Adjustment(adjusted, explanation, change, true, 0.0, false);
    }

    public StrategyPlan adjust(StrategyPlan previous, AttemptMetrics metrics, String outcome) {
        AttemptOutcome parsed = "SUCCESS".equalsIgnoreCase(outcome)
            ? AttemptOutcome.SUCCESS
            : "INVALID".equalsIgnoreCase(outcome) ? AttemptOutcome.INVALID : AttemptOutcome.FAILURE;
        return adjust(previous, metrics, parsed, null, MovementProfile.BALANCED).nextPlan();
    }

    public String explain(AttemptMetrics metrics, String outcome) {
        if ("SUCCESS".equalsIgnoreCase(outcome)) {
            return "Landed on the selected platform.";
        }
        if (metrics != null && !metrics.clean()) {
            return "Attempt excluded from learning because the world or player state changed.";
        }
        AttemptMetrics safe = metrics == null
            ? new AttemptMetrics(0, 0, 0, 0, 0, true)
            : metrics;
        FailureReason reason = safe.failureReason() == FailureReason.NONE
            ? inferFailure(safe)
            : safe.failureReason();
        return reason.explanation();
    }

    public Comparison compare(AttemptMetrics previous, AttemptMetrics current) {
        if (previous == null || current == null) {
            return new Comparison(0.0, 0, false);
        }
        double accuracyDelta = current.landingAccuracy() - previous.landingAccuracy();
        int tickDelta = current.ticks() - previous.ticks();
        boolean improved = current.failureReason() == FailureReason.NONE
            && (previous.failureReason() != FailureReason.NONE || accuracyDelta > 0.02 || tickDelta < 0);
        return new Comparison(accuracyDelta, tickDelta, improved);
    }

    public FailureReason inferFailure(AttemptMetrics metrics) {
        if (metrics == null) {
            return FailureReason.UNKNOWN;
        }
        if (metrics.failureReason() != FailureReason.NONE) {
            return metrics.failureReason();
        }
        if (metrics.overshoot() > 0.15) {
            return FailureReason.OVERSHOT;
        }
        if (metrics.shortfall() > 0.15) {
            return FailureReason.FELL_SHORT;
        }
        if (metrics.lateralError() > 0.6) {
            return FailureReason.MISSED_SIDE;
        }
        if (metrics.landingDistance() > 0.75) {
            return FailureReason.FELL_SHORT;
        }
        if (metrics.landingDistance() > 0.0 && metrics.landingDistance() < 0.30) {
            return FailureReason.OVERSHOT;
        }
        return FailureReason.UNKNOWN;
    }

    private StrategyPlan adjustForFailure(StrategyPlan previous, AttemptMetrics metrics, FailureReason reason) {
        StrategyPlan plan = previous;
        switch (reason) {
            case FELL_SHORT -> {
                plan = plan.withTakeoffTicks(Math.min(3, plan.takeoffTicks() + 1));
                plan = plan.withApproachSpeed(Math.min(1.0, plan.approachSpeed() + 0.10));
                if (!plan.sprint() && metrics.gap() > 1.2) {
                    plan = plan.withSprint(true);
                }
                if (metrics.gap() > 2.0 && plan.movementType().isJump()) {
                    plan = plan.withMovementType(MovementType.SPRINT_JUMP);
                }
            }
            case OVERSHOT -> {
                plan = plan.withTakeoffTicks(Math.max(-3, plan.takeoffTicks() - 1));
                plan = plan.withApproachSpeed(Math.max(0.4, plan.approachSpeed() - 0.15));
                if (metrics.gap() < 2.0) {
                    plan = plan.withSprint(false);
                }
            }
            case MISSED_SIDE -> {
                double direction = metrics.lateralError() >= 0.0 ? -1.0 : 1.0;
                plan = plan.withAimOffset(clampFloat(plan.aimOffset() + (float) (direction * 1.5), -8.0f, 8.0f));
                plan = plan.withStrafe(metrics.lateralError() >= 0.0 ? -1 : 1);
                plan = plan.withApproachSpeed(Math.max(0.4, plan.approachSpeed() - 0.05));
            }
            case FELL_OFF_PLATFORM -> {
                plan = plan.withApproachSpeed(Math.max(0.4, plan.approachSpeed() - 0.20));
                plan = plan.withSprint(false);
                plan = plan.withTakeoffTicks(Math.max(-3, plan.takeoffTicks() - 1));
            }
            case NO_HEADROOM -> {
                // The route must change. No timing parameter can fix low headroom.
            }
            case WRONG_TAKEOFF -> {
                if (metrics.shortfall() > metrics.overshoot()) {
                    plan = plan.withTakeoffTicks(Math.min(3, plan.takeoffTicks() + 1));
                    plan = plan.withApproachSpeed(Math.min(1.0, plan.approachSpeed() + 0.10));
                } else {
                    plan = plan.withTakeoffTicks(Math.max(-3, plan.takeoffTicks() - 1));
                }
            }
            case TIMEOUT -> {
                plan = plan.withJumpDelayTicks(Math.max(0, plan.jumpDelayTicks() - 1));
                plan = plan.withApproachSpeed(Math.min(1.0, plan.approachSpeed() + 0.10));
            }
            case BLOCK_NOT_READY -> {
                plan = plan.withWaitTicks(Math.min(200, Math.max(20, plan.waitTicks() + 20)));
            }
            default -> {
                if (metrics.landingDistance() > 0.75 || metrics.shortfall() > 0.15) {
                    plan = plan.withSprint(true)
                        .withTakeoffTicks(Math.min(3, plan.takeoffTicks() + 1));
                } else if ((metrics.landingDistance() > 0.0 && metrics.landingDistance() < 0.30)
                    || metrics.overshoot() > 0.15) {
                    plan = plan.withTakeoffTicks(Math.max(-3, plan.takeoffTicks() - 1));
                } else {
                    plan = plan.withTakeoffTicks(plan.takeoffTicks() >= 0 ? -1 : 1);
                }
                if (metrics.gap() > 2.7) {
                    plan = plan.withSprint(true);
                }
                if (metrics.heightDelta() > 0.8) {
                    plan = plan.withTakeoffTicks(Math.min(3, plan.takeoffTicks() + 1));
                }
            }
        }
        return plan;
    }

    private StrategyPlan ensureDifferent(StrategyPlan previous, StrategyPlan candidate, FailureReason reason) {
        if (reason == FailureReason.NO_HEADROOM) {
            return candidate;
        }
        StrategyPlan next = candidate;
        int guard = 0;
        while (next.parameterKey().equals(previous.parameterKey()) && guard < 16) {
            guard++;
            switch (guard % 6) {
                case 1 -> next = next.withSprint(!next.sprint());
                case 2 -> next = next.withTakeoffTicks(next.takeoffTicks() >= 3 ? -3 : next.takeoffTicks() + 1);
                case 3 -> {
                    float aim = next.aimOffset() + 1.0f;
                    if (aim > 8.0f) {
                        aim = -8.0f;
                    }
                    next = next.withAimOffset(aim);
                }
                case 4 -> next = next.withApproachSpeed(next.approachSpeed() >= 0.95 ? 0.6 : Math.min(1.0, next.approachSpeed() + 0.1));
                case 5 -> next = next.withJumpDelayTicks(next.jumpDelayTicks() >= 4 ? 0 : next.jumpDelayTicks() + 1);
                default -> {
                    float pitch = next.pitchOffset() + 1.0f;
                    if (pitch > 10.0f) {
                        pitch = -10.0f;
                    }
                    next = next.withPitchOffset(pitch);
                }
            }
        }
        if (next.parameterKey().equals(previous.parameterKey())) {
            next = next.withStrafe(previous.strafe() == 0 ? 1 : -previous.strafe());
        }
        return next;
    }

    private String describeChanges(StrategyPlan before, StrategyPlan after) {
        List<String> parts = new ArrayList<>();
        if (before.movementType() != after.movementType()) {
            parts.add("movement " + after.movementType().label());
        }
        if (before.takeoffTicks() != after.takeoffTicks()) {
            parts.add("takeoff " + signed(after.takeoffTicks()));
        }
        if (before.sprint() != after.sprint()) {
            parts.add(after.sprint() ? "sprint on" : "sprint off");
        }
        if (before.strafe() != after.strafe()) {
            parts.add("strafe " + signed(after.strafe()));
        }
        if (Float.compare(before.aimOffset(), after.aimOffset()) != 0) {
            parts.add("aim " + signed(after.aimOffset()));
        }
        if (Float.compare(before.pitchOffset(), after.pitchOffset()) != 0) {
            parts.add("pitch " + signed(after.pitchOffset()));
        }
        if (Math.abs(before.approachSpeed() - after.approachSpeed()) > 1e-6) {
            parts.add("speed " + format(after.approachSpeed()));
        }
        if (before.jumpDelayTicks() != after.jumpDelayTicks()) {
            parts.add("jump delay " + after.jumpDelayTicks());
        }
        if (before.waitTicks() != after.waitTicks()) {
            parts.add("wait " + after.waitTicks());
        }
        return parts.isEmpty() ? "no safe parameter change; choose another route" : String.join(", ", parts);
    }

    private static String accuracyNote(AttemptMetrics metrics) {
        if (metrics.landingAccuracy() <= 0.0) {
            return "";
        }
        return String.format(Locale.ROOT, " Landing accuracy %.2f.", metrics.landingAccuracy());
    }

    private static String signed(float value) {
        return String.format(Locale.ROOT, "%+.1f", value);
    }

    private static String signed(int value) {
        return value > 0 ? "+" + value : Integer.toString(value);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public record Comparison(double accuracyDelta, int tickDelta, boolean improved) {
    }
}

package com.parkourai.core.sense;

import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.RoutePlan;
import com.parkourai.core.model.RouteStep;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.TargetCandidate;
import com.parkourai.core.model.WorldSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RoutePlanner {
    private static final int MAX_BEAM = 8;
    private static final int MAX_BRANCH = 6;

    private final TargetSelector selector = new TargetSelector();

    public RoutePlan plan(
        WorldSnapshot world,
        Point3 playerPos,
        float yaw,
        Platform currentPlatform,
        Set<String> excludedIds,
        StrategyMemory memory,
        MovementProfile profile,
        Point3 goal,
        int maxSteps
    ) {
        if (world == null || currentPlatform == null || playerPos == null) {
            return RoutePlan.empty();
        }
        int steps = Math.max(1, Math.min(6, maxSteps));
        boolean goalBehind = goal != null && isBehind(playerPos, yaw, goal);

        if (goalBehind) {
            RoutePlan behindGoal = search(
                world, playerPos, yaw, currentPlatform, excludedIds, memory, profile,
                goal, steps, true, true
            );
            if (!behindGoal.isEmpty()) {
                return behindGoal;
            }
        }

        RoutePlan forward = search(
            world, playerPos, yaw, currentPlatform, excludedIds, memory, profile,
            goal, steps, false, goalBehind
        );
        if (!forward.isEmpty()) {
            return forward;
        }
        return search(
            world, playerPos, yaw, currentPlatform, excludedIds, memory, profile,
            goal, steps, true, goalBehind
        );
    }

    private RoutePlan search(
        WorldSnapshot world,
        Point3 playerPos,
        float yaw,
        Platform currentPlatform,
        Set<String> excludedIds,
        StrategyMemory memory,
        MovementProfile profile,
        Point3 goal,
        int maxSteps,
        boolean allowBehind,
        boolean goalBehind
    ) {
        double startGoalDist = goal == null
            ? 0.0
            : horizontalDistance(currentPlatform.centerX(), currentPlatform.centerZ(), goal);
        Path best = new Path(currentPlatform, List.of(), 0.0, yaw);
        List<Path> beam = new ArrayList<>();
        beam.add(best);

        for (int depth = 0; depth < maxSteps; depth++) {
            List<Path> next = new ArrayList<>();
            for (Path path : beam) {
                Platform from = path.lastPlatform;
                Set<String> excluded = new HashSet<>();
                if (excludedIds != null) {
                    excluded.addAll(excludedIds);
                }
                excluded.add(from.id());
                for (RouteStep previousStep : path.steps) {
                    excluded.add(previousStep.target().platform().id());
                }
                boolean previousWasJump = !path.steps.isEmpty()
                    && path.steps.get(path.steps.size() - 1).target().movementType().isJump();
                double evalX = depth == 0 ? playerPos.x() : from.centerX();
                double evalY = depth == 0 ? playerPos.y() : from.topY();
                double evalZ = depth == 0 ? playerPos.z() : from.centerZ();

                List<TargetCandidate> candidates = selector.evaluate(
                    world, evalX, evalY, evalZ, path.headingYaw, from, excluded,
                    memory, profile, allowBehind, goalBehind, previousWasJump
                );
                int branch = 0;
                for (TargetCandidate candidate : candidates) {
                    if (branch >= MAX_BRANCH) {
                        break;
                    }
                    if (path.contains(candidate.platform().id())) {
                        continue;
                    }
                    branch++;

                    ObstacleContext context = ObstacleContext.of(
                        candidate.gap(),
                        candidate.heightDelta(),
                        candidate.direction(),
                        candidate.platform(),
                        candidate.movementType()
                    );
                    String contextKey = context.key();
                    StrategyPlan stored = memory == null ? null : memory.activePlan(contextKey);
                    StrategyPlan plan = stored == null
                        ? StrategyPlan.baseline(candidate.movementType())
                        : stored;
                    if (plan.movementType() != candidate.movementType()) {
                        plan = plan.withMovementType(candidate.movementType());
                    }
                    if (candidate.movementType().requiresSprint() && !plan.sprint()) {
                        plan = plan.withSprint(true);
                    }

                    List<RouteStep> steps = new ArrayList<>(path.steps);
                    double cumulativeCandidate = path.score + candidate.score();
                    steps.add(new RouteStep(candidate, plan, contextKey, cumulativeCandidate));

                    double averageStepScore = cumulativeCandidate / steps.size();
                    double routeScore = averageStepScore - 0.9 * (steps.size() - 1);
                    if (goal != null) {
                        double endDistance = horizontalDistance(
                            candidate.platform().centerX(), candidate.platform().centerZ(), goal
                        );
                        routeScore += (endDistance - startGoalDist) * 0.9;
                        if (endDistance <= 1.5) {
                            routeScore -= 5.0;
                        }
                    } else {
                        double progress = Math.hypot(
                            candidate.platform().centerX() - playerPos.x(),
                            candidate.platform().centerZ() - playerPos.z()
                        );
                        routeScore -= Math.min(4.0, progress * 0.15);
                    }

                    float nextHeading = headingYaw(from, candidate.platform());
                    Path child = new Path(candidate.platform(), List.copyOf(steps), routeScore, nextHeading);
                    next.add(child);
                    if (isBetter(child, best)) {
                        best = child;
                    }
                }
            }
            if (next.isEmpty()) {
                break;
            }
            next.sort(Comparator.comparingDouble(Path::score)
                .thenComparing(Path::stepsSize, Comparator.reverseOrder()));
            Map<String, Path> unique = new LinkedHashMap<>();
            for (Path path : next) {
                unique.putIfAbsent(path.lastPlatform.id(), path);
                if (unique.size() >= MAX_BEAM) {
                    break;
                }
            }
            beam = new ArrayList<>(unique.values());
        }

        return best.steps.isEmpty() ? RoutePlan.empty() : new RoutePlan(best.steps);
    }

    private static boolean isBetter(Path candidate, Path best) {
        if (best.steps.isEmpty()) {
            return !candidate.steps.isEmpty();
        }
        if (candidate.score < best.score - 1e-6) {
            return true;
        }
        return Math.abs(candidate.score - best.score) <= 1e-6
            && candidate.steps.size() > best.steps.size();
    }

    private static float headingYaw(Platform from, Platform to) {
        double dx = to.centerX() - from.centerX();
        double dz = to.centerZ() - from.centerZ();
        if (Math.hypot(dx, dz) < 1e-6) {
            return 0.0f;
        }
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    private static boolean isBehind(Point3 playerPos, float yaw, Point3 goal) {
        double dx = goal.x() - playerPos.x();
        double dz = goal.z() - playerPos.z();
        double yawRad = Math.toRadians(yaw);
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double forward = dx * forwardX + dz * forwardZ;
        double right = dx * rightX + dz * rightZ;
        double angle = Math.toDegrees(Math.atan2(right, forward));
        return Direction8.fromAngle(angle).isBehind();
    }

    private static double horizontalDistance(double x, double z, Point3 goal) {
        return Math.hypot(goal.x() - x, goal.z() - z);
    }

    private static final class Path {
        final Platform lastPlatform;
        final List<RouteStep> steps;
        final double score;
        final float headingYaw;

        Path(Platform lastPlatform, List<RouteStep> steps, double score, float headingYaw) {
            this.lastPlatform = lastPlatform;
            this.steps = steps;
            this.score = score;
            this.headingYaw = headingYaw;
        }

        double score() {
            return score;
        }

        int stepsSize() {
            return steps.size();
        }

        boolean contains(String platformId) {
            if (lastPlatform.id().equals(platformId)) {
                return true;
            }
            for (RouteStep step : steps) {
                if (step.target().platform().id().equals(platformId)) {
                    return true;
                }
            }
            return false;
        }
    }
}

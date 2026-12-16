package com.parkourai.core.sense;

import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.StrategyRecord;
import com.parkourai.core.model.SurfaceCell;
import com.parkourai.core.model.TargetCandidate;
import com.parkourai.core.model.WorldSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class TargetSelector {
    private final MovementPlanner movementPlanner = new MovementPlanner();

    public Optional<TargetCandidate> select(
        WorldSnapshot world,
        double playerX,
        double playerY,
        double playerZ,
        float yaw,
        Platform currentPlatform,
        String previousPlatformId,
        StrategyMemory memory,
        MovementProfile profile,
        boolean allowBehind,
        boolean goalBehind
    ) {
        Set<String> excluded = new HashSet<>();
        if (previousPlatformId != null && !previousPlatformId.isBlank()) {
            excluded.add(previousPlatformId);
        }
        List<TargetCandidate> candidates = evaluate(
            world, playerX, playerY, playerZ, yaw, currentPlatform, excluded,
            memory, profile, allowBehind, goalBehind, false
        );
        return candidates.stream().findFirst();
    }

    public List<TargetCandidate> evaluate(
        WorldSnapshot world,
        double playerX,
        double playerY,
        double playerZ,
        float yaw,
        Platform currentPlatform,
        Set<String> excludedPlatformIds,
        StrategyMemory memory,
        MovementProfile profile,
        boolean allowBehind,
        boolean goalBehind,
        boolean previousWasJump
    ) {
        List<TargetCandidate> candidates = new ArrayList<>();
        if (world == null) {
            return candidates;
        }
        MovementProfile safeProfile = profile == null ? MovementProfile.BALANCED : profile;
        Set<String> excluded = excludedPlatformIds == null ? Set.of() : excludedPlatformIds;
        double yawRad = Math.toRadians(yaw);
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double originY = currentPlatform != null ? currentPlatform.topY() : playerY;

        for (Platform target : world.platforms()) {
            if (target == null || !target.hasHeadroom() || target.safeCells().isEmpty()) {
                continue;
            }
            if (currentPlatform != null && target.id().equals(currentPlatform.id())) {
                continue;
            }
            if (excluded.contains(target.id())) {
                continue;
            }

            double gap = currentPlatform != null
                ? Reachability.edgeGap(currentPlatform, target)
                : distanceToPlatformEdge(playerX, playerZ, target);
            double heightDelta = target.topY() - originY;

            Point2 closestOnTarget = target.closestPoint(playerX, playerZ, safeProfile.landingMargin());
            double dx = closestOnTarget.x() - playerX;
            double dz = closestOnTarget.z() - playerZ;
            if (Math.hypot(dx, dz) < 0.05) {
                dx = target.centerX() - playerX;
                dz = target.centerZ() - playerZ;
            }
            double forward = dx * forwardX + dz * forwardZ;
            double right = dx * rightX + dz * rightZ;
            double relativeAngle = Math.toDegrees(Math.atan2(right, forward));
            Direction8 direction = Direction8.fromAngle(relativeAngle);
            boolean behind = direction.isBehind();
            if (behind && !allowBehind) {
                continue;
            }

            boolean stairOrSlab = target.kind() == BlockKind.STAIR
                || target.kind() == BlockKind.SLAB
                || (currentPlatform != null
                    && (currentPlatform.kind() == BlockKind.STAIR || currentPlatform.kind() == BlockKind.SLAB));
            boolean walkReach = Reachability.canReach(currentPlatform, target, gap, heightDelta, false, safeProfile);
            boolean sprintReach = Reachability.canReach(currentPlatform, target, gap, heightDelta, true, safeProfile);
            if (!walkReach && !sprintReach) {
                continue;
            }
            if (heightDelta > 1.25 || heightDelta < -4.0) {
                continue;
            }
            if (gap <= 0.06 && heightDelta > 1.05) {
                continue;
            }

            boolean narrowSprintOnly = target.narrow() && !walkReach && sprintReach;
            if (narrowSprintOnly
                && safeProfile != MovementProfile.SKILLED
                && safeProfile != MovementProfile.EXPERIMENTAL) {
                continue;
            }

            MovementType type = movementPlanner.choose(
                currentPlatform, target, gap, heightDelta, direction, safeProfile, previousWasJump, false
            );
            if (type == MovementType.WAIT_FOR_BLOCK) {
                continue;
            }
            boolean sprintRequired = type.requiresSprint()
                || movementPlanner.requiresSprint(gap, heightDelta, target, safeProfile, direction);
            if (sprintRequired && !sprintReach) {
                continue;
            }
            if (!sprintRequired && !walkReach) {
                if (target.narrow()) {
                    continue;
                }
                type = gap > 2.8 ? MovementType.LONG_JUMP : MovementType.SPRINT_JUMP;
                sprintRequired = true;
            }

            double landingSafety = landingSafety(target);
            double headroom = target.hasHeadroom() ? 2.0 : 0.0;
            Point2 takeoffPoint = currentPlatform != null
                ? currentPlatform.closestPoint(closestOnTarget.x(), closestOnTarget.z(), safeProfile.landingMargin())
                : new Point2(playerX, playerZ);
            Point2 landingPoint = closestOnTarget;
            double distanceFromPlayer = Math.hypot(landingPoint.x() - playerX, landingPoint.z() - playerZ);

            double gapPenalty = gap;
            double heightPenalty = Math.max(0.0, heightDelta) * 2.0 + Math.abs(heightDelta) * 0.35;
            double anglePenalty = Math.abs(relativeAngle) / 180.0 * 1.4;
            double safetyPenalty = (1.0 - landingSafety) * 2.2;
            double behindPenalty = behind ? (goalBehind ? 0.8 : 6.0) : 0.0;
            double narrowPenalty = target.narrow() ? 0.7 : 0.0;
            double sidewaysPenalty = direction.isSideways() ? 0.5 : 0.0;
            double memoryBonus = memoryBonus(memory, gap, heightDelta, direction, target, type);
            double score = gapPenalty + heightPenalty + anglePenalty + safetyPenalty
                + behindPenalty + narrowPenalty + sidewaysPenalty - memoryBonus;

            candidates.add(new TargetCandidate(
                target,
                gap,
                heightDelta,
                direction,
                relativeAngle,
                type,
                score,
                landingSafety,
                headroom,
                takeoffPoint,
                landingPoint,
                behind,
                true,
                distanceFromPlayer
            ));
        }

        candidates.sort(Comparator.comparingDouble(TargetCandidate::score)
            .thenComparingDouble(TargetCandidate::gap)
            .thenComparingDouble(TargetCandidate::heightDelta));
        return candidates;
    }

    private static double memoryBonus(
        StrategyMemory memory,
        double gap,
        double heightDelta,
        Direction8 direction,
        Platform target,
        MovementType type
    ) {
        if (memory == null) {
            return 0.0;
        }
        ObstacleContext context = ObstacleContext.of(gap, heightDelta, direction, target, type);
        StrategyRecord record = memory.get(context.key());
        if (record == null) {
            return 0.0;
        }
        double bonus = 0.0;
        if (record.verified()) {
            bonus += 0.9 + 0.5 * record.confidence();
        } else if (record.successes() > 0) {
            bonus += 0.3 + 0.3 * record.confidence();
        }
        if (record.totalAttempts() >= 3 && record.successRate() < 0.3) {
            bonus -= 0.4;
        }
        return bonus;
    }

    private static double landingSafety(Platform target) {
        if (target == null || target.safeCells().isEmpty()) {
            return 0.0;
        }
        double safeArea = 0.0;
        for (SurfaceCell cell : target.safeCells()) {
            safeArea += cell.area();
        }
        double areaScore = Math.min(1.0, safeArea / 4.0);
        double narrowPenalty = target.narrow() ? 0.2 : 0.0;
        double safety = 0.45 + 0.35 * areaScore + (target.hasHeadroom() ? 0.20 : 0.0) - narrowPenalty;
        return Math.max(0.0, Math.min(1.0, safety));
    }

    private static double distanceToPlatformEdge(double x, double z, Platform platform) {
        double dx = Math.max(platform.minX() - x, Math.max(0.0, x - platform.maxX()));
        double dz = Math.max(platform.minZ() - z, Math.max(0.0, z - platform.maxZ()));
        return Math.hypot(dx, dz);
    }
}

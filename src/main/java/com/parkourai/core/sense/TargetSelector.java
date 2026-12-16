package com.parkourai.core.sense;

import com.parkourai.core.model.*;
import java.util.Comparator;
import java.util.Optional;

public final class TargetSelector {
    public Optional<TargetCandidate> select(WorldSnapshot world, double x, double y, double z,
                                             float yaw, String previousKey) {
        double fx = -Math.sin(Math.toRadians(yaw));
        double fz = Math.cos(Math.toRadians(yaw));
        return world.surfaces().stream()
            .filter(s -> !s.key().equals(previousKey))
            .map(s -> {
                double dx = s.centerX() - x, dz = s.centerZ() - z;
                double horizontal = Math.hypot(dx, dz);
                double dy = s.y() - y;
                double forward = dx * fx + dz * fz;
                double reach = horizontal + Math.max(0, dy) * 0.65 + Math.max(0, -dy) * 0.25;
                double score = reach + Math.max(0, -forward) * 2.0 + Math.abs(dy) * 0.8;
                return new TargetCandidate(s, horizontal, dy, score);
            })
            .filter(c -> c.gap() >= 0.8 && c.gap() <= 4.5)
            .filter(c -> c.heightDelta() >= -2.0 && c.heightDelta() <= 1.25)
            .min(Comparator.comparingDouble(TargetCandidate::score));
    }
}

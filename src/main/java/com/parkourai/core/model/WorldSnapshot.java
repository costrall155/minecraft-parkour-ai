package com.parkourai.core.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public record WorldSnapshot(List<Platform> platforms, long capturedAtNanos) {
    public WorldSnapshot {
        platforms = platforms == null ? List.of() : List.copyOf(platforms);
    }

    public Optional<Platform> platformById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        for (Platform platform : platforms) {
            if (platform.id().equals(id)) {
                return Optional.of(platform);
            }
        }
        return Optional.empty();
    }

    public Optional<Platform> platformAt(double x, double y, double z) {
        Platform best = null;
        double bestDelta = Double.MAX_VALUE;
        for (Platform platform : platforms) {
            if (!platform.containsAnywhere(x, z)) {
                continue;
            }
            double delta = Math.abs(platform.topY() - y);
            if (delta <= 0.65 && delta < bestDelta) {
                best = platform;
                bestDelta = delta;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<Platform> platformBelow(double x, double y, double z, double maxDrop) {
        Platform best = null;
        double bestDelta = Double.MAX_VALUE;
        for (Platform platform : platforms) {
            if (!platform.containsAnywhere(x, z)) {
                continue;
            }
            double delta = y - platform.topY();
            if (delta >= -0.2 && delta <= maxDrop && delta < bestDelta) {
                best = platform;
                bestDelta = delta;
            }
        }
        return Optional.ofNullable(best);
    }

    public Set<String> platformIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (Platform platform : platforms) {
            ids.add(platform.id());
        }
        return ids;
    }

    public Set<String> addedPlatformIds(WorldSnapshot previous) {
        if (previous == null) {
            return Set.of();
        }
        Set<String> added = new LinkedHashSet<>(platformIds());
        added.removeAll(previous.platformIds());
        return added;
    }

    public Set<String> removedPlatformIds(WorldSnapshot previous) {
        if (previous == null) {
            return Set.of();
        }
        Set<String> removed = new LinkedHashSet<>(previous.platformIds());
        removed.removeAll(platformIds());
        return removed;
    }
}

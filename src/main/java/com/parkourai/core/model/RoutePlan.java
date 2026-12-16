package com.parkourai.core.model;

import java.util.List;
import java.util.Optional;

public record RoutePlan(List<RouteStep> steps) {
    public RoutePlan {
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    public static RoutePlan empty() {
        return new RoutePlan(List.of());
    }

    public boolean isEmpty() {
        return steps.isEmpty();
    }

    public Optional<RouteStep> first() {
        return steps.isEmpty() ? Optional.empty() : Optional.of(steps.get(0));
    }

    public Optional<RouteStep> second() {
        return steps.size() < 2 ? Optional.empty() : Optional.of(steps.get(1));
    }

    public int size() {
        return steps.size();
    }
}

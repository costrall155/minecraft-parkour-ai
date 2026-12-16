package com.parkourai.core.model;

import java.util.List;

public record CourseDefinition(
    String name,
    Point3 start,
    List<Point3> checkpoints,
    Point3 finish,
    Bounds bounds,
    double markerRadius,
    boolean repeat,
    boolean useBoundaries,
    ResetMode resetMode,
    String resetCommand
) {
    public CourseDefinition {
        if (name == null || name.isBlank()) {
            name = "default";
        }
        checkpoints = checkpoints == null ? List.of() : List.copyOf(checkpoints);
        if (bounds == null) {
            bounds = Bounds.empty();
        }
        markerRadius = Math.max(0.5, markerRadius);
        if (resetMode == null) {
            resetMode = ResetMode.NONE;
        }
        if (resetCommand == null) {
            resetCommand = "";
        }
    }

    public static CourseDefinition empty() {
        return new CourseDefinition(
            "default", null, List.of(), null, Bounds.empty(), 1.5,
            true, false, ResetMode.NONE, ""
        );
    }

    public boolean hasStart() {
        return start != null;
    }

    public boolean hasFinish() {
        return finish != null;
    }

    public boolean isConfigured() {
        return start != null || finish != null || !checkpoints.isEmpty();
    }
}

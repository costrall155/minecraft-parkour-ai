package com.parkourai.core.model;

import java.util.List;

public record WorldSnapshot(List<Surface> surfaces, long capturedAtNanos) {
    public WorldSnapshot { surfaces = List.copyOf(surfaces); }
}

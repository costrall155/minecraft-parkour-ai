package com.parkourai.core.model;

public record Surface(int x, double y, int z) {
    public double centerX() { return x + 0.5; }
    public double centerZ() { return z + 0.5; }
    public String key() { return x + ":" + Math.round(y * 16.0) + ":" + z; }
}

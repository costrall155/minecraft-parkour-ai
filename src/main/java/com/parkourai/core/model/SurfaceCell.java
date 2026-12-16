package com.parkourai.core.model;

public record SurfaceCell(
    int x,
    int y,
    int z,
    double topY,
    double minX,
    double maxX,
    double minZ,
    double maxZ,
    BlockKind kind,
    boolean headroom,
    String blockId
) {
    public SurfaceCell {
        if (kind == null) kind = BlockKind.OTHER;
        if (blockId == null) blockId = "";
        if (maxX < minX) {
            double swap = minX;
            minX = maxX;
            maxX = swap;
        }
        if (maxZ < minZ) {
            double swap = minZ;
            minZ = maxZ;
            maxZ = swap;
        }
    }

    public double centerX() {
        return (minX + maxX) * 0.5;
    }

    public double centerZ() {
        return (minZ + maxZ) * 0.5;
    }

    public double widthX() {
        return maxX - minX;
    }

    public double widthZ() {
        return maxZ - minZ;
    }

    public double area() {
        return Math.max(0.0, widthX()) * Math.max(0.0, widthZ());
    }

    public String key() {
        return x + ":" + Math.round(topY * 16.0) + ":" + z;
    }

    public boolean walkable() {
        return headroom && topY > y + 0.01;
    }
}

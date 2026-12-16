package com.parkourai.core.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class Platform {
    private final String id;
    private final List<SurfaceCell> cells;
    private final List<SurfaceCell> safeCells;
    private final double topY;
    private final double minX;
    private final double maxX;
    private final double minZ;
    private final double maxZ;
    private final BlockKind kind;
    private final boolean narrow;
    private final boolean hasHeadroom;
    private final int cellCount;
    private final double area;

    public Platform(List<SurfaceCell> cells) {
        if (cells == null || cells.isEmpty()) {
            throw new IllegalArgumentException("A platform needs at least one surface cell.");
        }
        List<SurfaceCell> copy = new ArrayList<>(cells);
        copy.sort(Comparator.comparingInt(SurfaceCell::x)
            .thenComparingInt(SurfaceCell::z)
            .thenComparingDouble(SurfaceCell::topY));
        this.cells = List.copyOf(copy);

        List<SurfaceCell> safe = new ArrayList<>();
        double loX = Double.POSITIVE_INFINITY;
        double hiX = Double.NEGATIVE_INFINITY;
        double loZ = Double.POSITIVE_INFINITY;
        double hiZ = Double.NEGATIVE_INFINITY;
        double sumTop = 0.0;
        boolean stair = false;
        boolean slab = false;
        boolean other = false;
        for (SurfaceCell cell : copy) {
            if (cell.headroom()) {
                safe.add(cell);
            }
            loX = Math.min(loX, cell.minX());
            hiX = Math.max(hiX, cell.maxX());
            loZ = Math.min(loZ, cell.minZ());
            hiZ = Math.max(hiZ, cell.maxZ());
            sumTop += cell.topY();
            if (cell.kind() == BlockKind.STAIR) {
                stair = true;
            } else if (cell.kind() == BlockKind.SLAB) {
                slab = true;
            } else if (cell.kind() == BlockKind.OTHER) {
                other = true;
            }
        }
        this.safeCells = List.copyOf(safe);
        this.topY = sumTop / copy.size();
        this.minX = loX;
        this.maxX = hiX;
        this.minZ = loZ;
        this.maxZ = hiZ;
        this.kind = stair ? BlockKind.STAIR : slab ? BlockKind.SLAB : other ? BlockKind.OTHER : BlockKind.FULL;
        this.hasHeadroom = !safe.isEmpty();
        this.cellCount = copy.size();
        this.area = Math.max(0.0, hiX - loX) * Math.max(0.0, hiZ - loZ);
        this.narrow = Math.min(hiX - loX, hiZ - loZ) <= 1.05 || cellCount == 1;
        SurfaceCell first = copy.get(0);
        this.id = "p:" + first.x() + ":" + Math.round(topY * 16.0) + ":" + first.z();
    }

    public static Platform of(SurfaceCell... cells) {
        return new Platform(List.of(cells));
    }

    public String id() {
        return id;
    }

    public List<SurfaceCell> cells() {
        return cells;
    }

    public List<SurfaceCell> safeCells() {
        return safeCells;
    }

    public double topY() {
        return topY;
    }

    public double minX() {
        return minX;
    }

    public double maxX() {
        return maxX;
    }

    public double minZ() {
        return minZ;
    }

    public double maxZ() {
        return maxZ;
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
        return area;
    }

    public BlockKind kind() {
        return kind;
    }

    public boolean narrow() {
        return narrow;
    }

    public boolean hasHeadroom() {
        return hasHeadroom;
    }

    public int cellCount() {
        return cellCount;
    }

    public boolean contains(double x, double z, double margin) {
        return x >= minX + margin && x <= maxX - margin && z >= minZ + margin && z <= maxZ - margin;
    }

    public boolean containsAnywhere(double x, double z) {
        return x >= minX - 0.05 && x <= maxX + 0.05 && z >= minZ - 0.05 && z <= maxZ + 0.05;
    }

    public double edgeDistance(double x, double z) {
        double dx = Math.min(x - minX, maxX - x);
        double dz = Math.min(z - minZ, maxZ - z);
        return Math.min(dx, dz);
    }

    public Point2 closestPoint(double x, double z, double inset) {
        double maxInsetX = Math.max(0.0, (maxX - minX) * 0.5 - 0.05);
        double maxInsetZ = Math.max(0.0, (maxZ - minZ) * 0.5 - 0.05);
        double ix = Math.min(Math.max(0.0, inset), maxInsetX);
        double iz = Math.min(Math.max(0.0, inset), maxInsetZ);
        double px = Math.max(minX + ix, Math.min(maxX - ix, x));
        double pz = Math.max(minZ + iz, Math.min(maxZ - iz, z));
        return new Point2(px, pz);
    }

    public Point2 center() {
        return new Point2(centerX(), centerZ());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Platform platform && id.equals(platform.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Platform[" + id + ", top=" + topY + ", area=" + area + ", narrow=" + narrow + "]";
    }
}

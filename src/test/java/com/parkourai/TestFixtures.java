package com.parkourai;

import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point2;
import com.parkourai.core.model.SurfaceCell;
import com.parkourai.core.model.TargetCandidate;
import com.parkourai.core.model.WorldSnapshot;

import java.util.ArrayList;
import java.util.List;

final class TestFixtures {
    private TestFixtures() {
    }

    static SurfaceCell cell(int x, int y, int z) {
        return cell(x, y, z, BlockKind.FULL, true);
    }

    static SurfaceCell slabCell(int x, int y, int z) {
        return cell(x, y, z, BlockKind.SLAB, true);
    }

    static SurfaceCell stairCell(int x, int y, int z) {
        return cell(x, y, z, BlockKind.STAIR, true);
    }

    static SurfaceCell blockedCell(int x, int y, int z) {
        return cell(x, y, z, BlockKind.FULL, false);
    }

    static SurfaceCell cell(int x, int y, int z, BlockKind kind, boolean headroom) {
        double height = kind == BlockKind.SLAB ? 0.5 : 1.0;
        return new SurfaceCell(x, y, z, y + height, x, x + 1.0, z, z + 1.0, kind, headroom, "test");
    }

    static Platform block(int x, int y, int z, int widthX, int depthZ, BlockKind kind) {
        List<SurfaceCell> cells = new ArrayList<>();
        for (int dx = 0; dx < widthX; dx++) {
            for (int dz = 0; dz < depthZ; dz++) {
                cells.add(cell(x + dx, y, z + dz, kind, true));
            }
        }
        return new Platform(cells);
    }

    static Platform block(int x, int z, int widthX, int depthZ) {
        return block(x, 0, z, widthX, depthZ, BlockKind.FULL);
    }

    static Platform block(int x, int z) {
        return block(x, 0, z, 1, 1, BlockKind.FULL);
    }

    static Platform narrow(int x, int y, int z) {
        return new Platform(List.of(cell(x, y, z)));
    }

    static Platform slab(int x, int y, int z, int widthX, int depthZ) {
        return block(x, y, z, widthX, depthZ, BlockKind.SLAB);
    }

    static Platform stairs(int x, int y, int z) {
        return new Platform(List.of(stairCell(x, y, z)));
    }

    static WorldSnapshot world(Platform... platforms) {
        return new WorldSnapshot(List.of(platforms), 1L);
    }

    static TargetCandidate candidate(
        Platform target,
        double gap,
        double heightDelta,
        Direction8 direction,
        MovementType type,
        Point2 takeoff
    ) {
        double angle = switch (direction) {
            case AHEAD -> 0.0;
            case AHEAD_RIGHT -> 45.0;
            case RIGHT -> 90.0;
            case BEHIND_RIGHT -> 135.0;
            case BEHIND -> 180.0;
            case BEHIND_LEFT -> -135.0;
            case LEFT -> -90.0;
            case AHEAD_LEFT -> -45.0;
        };
        Point2 landing = target.center();
        return new TargetCandidate(
            target, gap, heightDelta, direction, angle, type, 1.0, 0.8, 2.0,
            takeoff, landing, direction.isBehind(), true,
            Math.hypot(landing.x() - takeoff.x(), landing.z() - takeoff.z())
        );
    }
}

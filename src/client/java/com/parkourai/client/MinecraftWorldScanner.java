package com.parkourai.client;

import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.SurfaceCell;
import com.parkourai.core.model.WorldSnapshot;
import com.parkourai.core.sense.PlatformGrouper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

final class MinecraftWorldScanner {
    private final PlatformGrouper grouper = new PlatformGrouper();

    WorldSnapshot scan(Level level, BlockPos center, int radius) {
        List<SurfaceCell> cells = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int safeRadius = Math.max(4, Math.min(14, radius));
        int minY = center.getY() - 4;
        int maxY = center.getY() + 5;

        for (int x = center.getX() - safeRadius; x <= center.getX() + safeRadius; x++) {
            for (int z = center.getZ() - safeRadius; z <= center.getZ() + safeRadius; z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    if (shape.isEmpty()) {
                        continue;
                    }
                    double top = shape.max(Direction.Axis.Y);
                    if (top <= 0.01) {
                        continue;
                    }
                    double minX = x + shape.min(Direction.Axis.X);
                    double maxX = x + shape.max(Direction.Axis.X);
                    double minZ = z + shape.min(Direction.Axis.Z);
                    double maxZ = z + shape.max(Direction.Axis.Z);
                    double topY = y + top;

                    BlockKind kind;
                    if (state.getBlock() instanceof StairBlock) {
                        kind = BlockKind.STAIR;
                    } else if (state.getBlock() instanceof SlabBlock) {
                        kind = BlockKind.SLAB;
                    } else if (top >= 0.99) {
                        kind = BlockKind.FULL;
                    } else {
                        kind = BlockKind.OTHER;
                    }
                    boolean headroom = hasHeadroom(level, pos.getX(), pos.getY(), pos.getZ(), topY);
                    cells.add(new SurfaceCell(
                        x, y, z, topY, minX, maxX, minZ, maxZ, kind, headroom,
                        state.getBlock().getDescriptionId()
                    ));
                }
            }
        }

        List<Platform> platforms = grouper.group(cells);
        return new WorldSnapshot(platforms, System.nanoTime());
    }

    private static boolean hasHeadroom(Level level, int baseX, int baseY, int baseZ, double topY) {
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= 2; dy++) {
            above.set(baseX, baseY + dy, baseZ);
            if (!level.isLoaded(above)) {
                continue;
            }
            BlockState state = level.getBlockState(above);
            if (state.isAir()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, above);
            if (shape.isEmpty()) {
                continue;
            }
            double shapeMin = above.getY() + shape.min(Direction.Axis.Y);
            double shapeMax = above.getY() + shape.max(Direction.Axis.Y);
            if (shapeMax > topY + 0.05 && shapeMin < topY + 1.8) {
                return false;
            }
        }
        return true;
    }
}

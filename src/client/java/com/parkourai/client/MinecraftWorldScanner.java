package com.parkourai.client;

import com.parkourai.core.model.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;

final class MinecraftWorldScanner {
    WorldSnapshot scan(Level level, BlockPos center) {
        List<Surface> surfaces = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - 8; x <= center.getX() + 8; x++) {
            for (int z = center.getZ() - 8; z <= center.getZ() + 8; z++) {
                for (int y = center.getY() - 4; y <= center.getY() + 4; y++) {
                    pos.set(x, y, z);
                    VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                    if (!shape.isEmpty()) {
                        double top = shape.max(Direction.Axis.Y);
                        if (top > 0.0) surfaces.add(new Surface(x, y + top, z));
                    }
                }
            }
        }
        return new WorldSnapshot(surfaces, System.nanoTime());
    }
}

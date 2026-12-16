package com.parkourai.core.sense;

import com.parkourai.core.model.Platform;
import com.parkourai.core.model.SurfaceCell;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PlatformGrouper {
    public List<Platform> group(List<SurfaceCell> cells) {
        if (cells == null || cells.isEmpty()) {
            return List.of();
        }
        Map<String, SurfaceCell> byCell = new LinkedHashMap<>();
        for (SurfaceCell cell : cells) {
            String key = key(cell.x(), cell.z(), bucket(cell.topY()));
            byCell.putIfAbsent(key, cell);
        }

        Set<String> visited = new HashSet<>();
        List<Platform> platforms = new ArrayList<>();
        for (Map.Entry<String, SurfaceCell> entry : byCell.entrySet()) {
            if (!visited.add(entry.getKey())) {
                continue;
            }
            SurfaceCell seed = entry.getValue();
            int topBucket = bucket(seed.topY());
            List<SurfaceCell> group = new ArrayList<>();
            Deque<SurfaceCell> queue = new ArrayDeque<>();
            queue.add(seed);
            while (!queue.isEmpty()) {
                SurfaceCell cell = queue.poll();
                group.add(cell);
                SurfaceCell east = byCell.get(key(cell.x() + 1, cell.z(), topBucket));
                SurfaceCell west = byCell.get(key(cell.x() - 1, cell.z(), topBucket));
                SurfaceCell south = byCell.get(key(cell.x(), cell.z() + 1, topBucket));
                SurfaceCell north = byCell.get(key(cell.x(), cell.z() - 1, topBucket));
                addIfUnvisited(east, topBucket, visited, queue);
                addIfUnvisited(west, topBucket, visited, queue);
                addIfUnvisited(south, topBucket, visited, queue);
                addIfUnvisited(north, topBucket, visited, queue);
            }
            Platform platform = new Platform(group);
            if (platform.hasHeadroom()) {
                platforms.add(platform);
            }
        }
        return platforms;
    }

    private static void addIfUnvisited(
        SurfaceCell cell,
        int topBucket,
        Set<String> visited,
        Deque<SurfaceCell> queue
    ) {
        if (cell == null) {
            return;
        }
        String key = key(cell.x(), cell.z(), topBucket);
        if (visited.add(key)) {
            queue.add(cell);
        }
    }

    private static String key(int x, int z, int topBucket) {
        return x + ":" + z + ":" + topBucket;
    }

    private static int bucket(double topY) {
        return (int) Math.round(topY * 16.0);
    }
}

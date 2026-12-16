package com.parkourai.core.training;

import com.parkourai.core.model.WorldSnapshot;

import java.util.Set;

public final class DelayedBlockWaiter {
    private final int maxWaitTicks;
    private String targetPlatformId;
    private Set<String> knownPlatformIds = Set.of();
    private int waitedTicks;
    private boolean waiting;

    public DelayedBlockWaiter(int maxWaitTicks) {
        this.maxWaitTicks = Math.max(1, maxWaitTicks);
    }

    public void begin(String targetPlatformId) {
        this.targetPlatformId = targetPlatformId;
        this.knownPlatformIds = Set.of();
        this.waitedTicks = 0;
        this.waiting = true;
    }

    public void beginForNewPlatform(WorldSnapshot snapshot) {
        this.targetPlatformId = null;
        this.knownPlatformIds = snapshot == null ? Set.of() : Set.copyOf(snapshot.platformIds());
        this.waitedTicks = 0;
        this.waiting = true;
    }

    public boolean isWaiting() {
        return waiting;
    }

    public String targetPlatformId() {
        return targetPlatformId;
    }

    public int waitedTicks() {
        return waitedTicks;
    }

    public boolean targetPresent(WorldSnapshot snapshot) {
        if (snapshot == null) {
            return false;
        }
        if (targetPlatformId == null) {
            for (String id : snapshot.platformIds()) {
                if (!knownPlatformIds.contains(id)) {
                    return true;
                }
            }
            return false;
        }
        return snapshot.platformById(targetPlatformId).isPresent();
    }

    public void tick() {
        if (waiting) {
            waitedTicks++;
        }
    }

    public boolean timedOut() {
        return waiting && waitedTicks > maxWaitTicks;
    }

    public void reset() {
        waiting = false;
        targetPlatformId = null;
        knownPlatformIds = Set.of();
        waitedTicks = 0;
    }
}

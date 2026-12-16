package com.parkourai.core.training;

import com.parkourai.core.model.WorldSnapshot;

public final class DelayedBlockWaiter {
    private final int maxWaitTicks;
    private String targetPlatformId;
    private int waitedTicks;
    private boolean waiting;

    public DelayedBlockWaiter(int maxWaitTicks) {
        this.maxWaitTicks = Math.max(1, maxWaitTicks);
    }

    public void begin(String targetPlatformId) {
        this.targetPlatformId = targetPlatformId;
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
        return snapshot != null
            && targetPlatformId != null
            && snapshot.platformById(targetPlatformId).isPresent();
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
        waitedTicks = 0;
    }
}

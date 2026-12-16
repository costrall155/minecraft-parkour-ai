package com.parkourai.client;

import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.model.*;
import com.parkourai.core.sense.TargetSelector;
import com.parkourai.storage.SqliteStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;
import java.sql.SQLException;

final class ParkourController {
    private static final MinecraftWorldScanner SCANNER = new MinecraftWorldScanner();
    private static final TargetSelector SELECTOR = new TargetSelector();
    private static final LearningEngine LEARNER = new LearningEngine();
    private static SqliteStore store;
    private static boolean running, paused, hud = true, stats;
    private static boolean kWasDown, lWasDown, hWasDown, jWasDown;
    private static boolean jumpIssued;
    private static TargetCandidate target;
    private static String previousKey = "";
    private static StrategyPlan plan = StrategyPlan.baseline();
    private static double startX, startY, startZ, bestDistance = Double.MAX_VALUE;
    private static int attemptTicks;
    private static String lastMessage = "Press K to start";
    private static String nextChange = "None";

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) { release(mc); return; }
        long window = mc.getWindow().handle();
        boolean k = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_K) == GLFW.GLFW_PRESS;
        boolean l = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_L) == GLFW.GLFW_PRESS;
        boolean h = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_H) == GLFW.GLFW_PRESS;
        boolean j = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_J) == GLFW.GLFW_PRESS;
        if (k && !kWasDown) {
            running = !running;
            paused = false;
            if (!running) release(mc); else begin(mc.player);
        }
        if (l && !lWasDown && running) { paused = !paused; release(mc); }
        if (h && !hWasDown) hud = !hud;
        if (j && !jWasDown) stats = !stats;
        kWasDown = k; lWasDown = l; hWasDown = h; jWasDown = j;
        if (!running || paused || mc.screen != null) { release(mc); return; }

        LocalPlayer p = mc.player;
        if (p.isPassenger() || p.isDeadOrDying()) {
            stop(mc, "Stopped: player state is not safe for a run.");
            return;
        }

        if (attemptTicks++ == 0) {
            startX = p.getX(); startY = p.getY(); startZ = p.getZ();
            bestDistance = Double.MAX_VALUE;
        }

        WorldSnapshot snapshot = SCANNER.scan(mc.level, p.blockPosition());
        if (target == null || snapshot.surfaces().stream()
                .noneMatch(s -> s.key().equals(target.surface().key()))) {
            target = SELECTOR.select(snapshot, p.getX(), p.getY(), p.getZ(),
                p.getYRot(), previousKey).orElse(null);
            jumpIssued = false;
            if (target == null) {
                release(mc);
                lastMessage = "Waiting for a reachable platform ahead";
                return;
            }
            String context = context(target);
            try {
                if (store == null) {
                    store = new SqliteStore(mc.gameDirectory.toPath()
                        .resolve("config/parkour-ai/parkour.db"));
                }
                plan = store.loadPlan(context);
            } catch (Exception ex) {
                lastMessage = "Storage unavailable: " + ex.getMessage();
            }
        }

        double dx = target.surface().centerX() - p.getX();
        double dz = target.surface().centerZ() - p.getZ();
        double distance = Math.hypot(dx, dz);

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0)
            + plan.aimOffset();
        float yawError = wrapDegrees(desiredYaw - p.getYRot());
        float nextYaw = p.getYRot() + clamp(yawError, -4.5f, 4.5f);
        p.setYRot(nextYaw);
        p.setYHeadRot(nextYaw);

        // Only move forward once the view is reasonably aligned with the target.
        boolean aligned = Math.abs(yawError) <= 22.0f;
        boolean moving = aligned && distance > 0.82;
        key(mc, mc.options.keyUp, moving);
        key(mc, mc.options.keySprint, moving && plan.sprint() && distance > 1.1);
        key(mc, mc.options.keyLeft, moving && plan.strafe() < 0);
        key(mc, mc.options.keyRight, moving && plan.strafe() > 0);

        // Send a single jump press instead of holding jump across several ticks.
        double takeoffDistance = Math.max(1.05, Math.min(2.15, target.gap() * 0.72));
        boolean jumpNow = aligned && p.onGround() && !jumpIssued
            && distance <= takeoffDistance && distance > 0.78;
        key(mc, mc.options.keyJump, jumpNow);
        if (jumpNow) jumpIssued = true;

        bestDistance = Math.min(bestDistance, distance);
        if (distance < 0.75 && p.onGround()) {
            previousKey = target.surface().key();
            complete(mc, p, true);
        } else if (attemptTicks > 100 && p.onGround()
                && Math.abs(p.getX() - startX) + Math.abs(p.getZ() - startZ) < 0.2) {
            complete(mc, p, false);
        } else if (p.getY() < startY - 3.0) {
            complete(mc, p, false);
        }
    }

    private static void begin(LocalPlayer p) {
        target = null;
        previousKey = "";
        jumpIssued = false;
        attemptTicks = 0;
        lastMessage = "Scanning parkour course";
    }

    private static void complete(Minecraft mc, LocalPlayer p, boolean success) {
        double landing = Math.max(0.0, bestDistance);
        AttemptMetrics metrics = new AttemptMetrics(
            target == null ? 0 : target.gap(),
            target == null ? 0 : target.heightDelta(),
            landing,
            p.getDeltaMovement().horizontalDistance(),
            attemptTicks,
            true
        );
        String outcome = success ? "SUCCESS" : "FAILURE";
        String context = target == null ? "unknown" : context(target);
        String explanation = LEARNER.explain(metrics, outcome);
        StrategyPlan changed = LEARNER.adjust(plan, metrics, outcome);
        try {
            if (store != null) store.saveAttempt(context, outcome, explanation, metrics, changed);
        } catch (SQLException ex) {
            lastMessage = "Database write failed: " + ex.getMessage();
        }
        lastMessage = explanation;
        nextChange = changed.encode();
        plan = changed;
        target = null;
        jumpIssued = false;
        attemptTicks = 0;
        release(mc);
        if (!success) p.setDeltaMovement(0, 0, 0);
    }

    private static String context(TargetCandidate t) {
        return Math.round(t.gap() * 2) + ":" + Math.round(t.heightDelta() * 2);
    }

    private static float wrapDegrees(float angle) {
        angle %= 360.0f;
        if (angle >= 180.0f) angle -= 360.0f;
        if (angle < -180.0f) angle += 360.0f;
        return angle;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void key(Minecraft mc, net.minecraft.client.KeyMapping mapping, boolean down) {
        mapping.setDown(down);
    }

    private static void release(Minecraft mc) {
        if (mc == null) return;
        key(mc, mc.options.keyUp, false);
        key(mc, mc.options.keyDown, false);
        key(mc, mc.options.keyLeft, false);
        key(mc, mc.options.keyRight, false);
        key(mc, mc.options.keyJump, false);
        key(mc, mc.options.keySprint, false);
    }

    private static void stop(Minecraft mc, String reason) {
        running = false;
        target = null;
        jumpIssued = false;
        release(mc);
        lastMessage = reason;
    }

    static boolean isHudVisible() { return hud; }
    static boolean isStatsVisible() { return stats; }
    static String hudState() {
        return !running ? "OFF" : paused ? "PAUSED"
            : target == null ? "WAITING FOR BLOCK" : "RUNNING";
    }
    static String hudTarget() {
        return target == null ? "None"
            : String.format(java.util.Locale.ROOT, "gap %.2f | height %+.2f",
                target.gap(), target.heightDelta());
    }
    static String hudLast() { return lastMessage; }
    static String hudNext() { return nextChange; }
    static String hudStats() {
        try { return store == null ? "No attempts yet" : store.stats(); }
        catch (Exception e) { return "Statistics unavailable"; }
    }
}

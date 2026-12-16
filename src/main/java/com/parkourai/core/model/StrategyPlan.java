package com.parkourai.core.model;

public record StrategyPlan(int takeoffTicks, boolean sprint, int strafe, float aimOffset) {
    public StrategyPlan {
        takeoffTicks = Math.max(-3, Math.min(3, takeoffTicks));
        strafe = Math.max(-1, Math.min(1, strafe));
        aimOffset = Math.max(-8.0f, Math.min(8.0f, aimOffset));
    }
    public static StrategyPlan baseline() { return new StrategyPlan(0, true, 0, 0.0f); }
    public String encode() { return takeoffTicks + "," + sprint + "," + strafe + "," + aimOffset; }
    public static StrategyPlan decode(String value) {
        try {
            String[] p = value.split(",");
            return new StrategyPlan(Integer.parseInt(p[0]), Boolean.parseBoolean(p[1]),
                Integer.parseInt(p[2]), Float.parseFloat(p[3]));
        } catch (RuntimeException ex) { return baseline(); }
    }
}

package com.parkourai.core.control;

import com.parkourai.core.model.Point3;

public record PlayerState(
    double x,
    double y,
    double z,
    float yaw,
    float pitch,
    boolean onGround,
    boolean sprinting,
    double verticalVelocity,
    double horizontalSpeed,
    boolean inWater,
    boolean flying,
    boolean passenger,
    boolean dead,
    boolean spectator
) {
    public Point3 position() {
        return new Point3(x, y, z);
    }

    public boolean controllable() {
        return !dead && !passenger && !spectator && !flying;
    }
}

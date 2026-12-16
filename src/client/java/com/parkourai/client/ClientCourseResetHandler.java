package com.parkourai.client;

import com.parkourai.core.model.Point3;
import com.parkourai.core.model.ResetMode;
import com.parkourai.core.training.CourseResetHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.Locale;

final class ClientCourseResetHandler implements CourseResetHandler {
    private final Minecraft mc;
    private final ResetMode mode;

    ClientCourseResetHandler(Minecraft mc, ResetMode mode) {
        this.mc = mc;
        this.mode = mode;
    }

    @Override
    public boolean reset(Point3 start) {
        if (start == null || mode != ResetMode.TELEPORT_TO_START) {
            return false;
        }
        if (!mc.hasSingleplayerServer()) {
            return false;
        }
        LocalPlayer player = mc.player;
        if (player == null || player.connection == null) {
            return false;
        }
        // Only a fixed local teleport command built from configured numeric markers is sent.
        // The config's free-form resetCommand is never executed automatically.
        String command = String.format(Locale.ROOT, "tp @s %.3f %.3f %.3f", start.x(), start.y(), start.z());
        player.connection.sendCommand(command);
        return true;
    }

    @Override
    public String name() {
        return mode == ResetMode.TELEPORT_TO_START ? "singleplayer teleport to start" : "none";
    }
}

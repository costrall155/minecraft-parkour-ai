package com.parkourai.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ParkourAiClient implements ClientModInitializer {
    public static final String MOD_ID = "minecraft-parkour-ai";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(ParkourController::tick);
        HudRenderCallback.EVENT.register((graphics, tickCounter) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!ParkourController.isHudVisible() || mc.options.hideGui) return;
            int y = 8;
            graphics.drawString(mc.font, "Parkour AI  [" + ParkourController.hudState() + "]", 8, y, 0xFFFFFF, true); y += 12;
            graphics.drawString(mc.font, "Target: " + ParkourController.hudTarget(), 8, y, 0xDDDDDD, true); y += 12;
            graphics.drawString(mc.font, "Last: " + ParkourController.hudLast(), 8, y, 0xFFCC88, true); y += 12;
            graphics.drawString(mc.font, "Next plan: " + ParkourController.hudNext(), 8, y, 0x88FFAA, true);
            if (ParkourController.isStatsVisible()) graphics.drawString(mc.font, ParkourController.hudStats(), 8, y + 16, 0xFFFFFF, true);
        });
        LOGGER.info("Minecraft Parkour AI loaded. K=start/stop, L=pause, H=HUD, J=statistics.");
    }
}

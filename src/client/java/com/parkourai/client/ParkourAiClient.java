package com.parkourai.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ParkourAiClient implements ClientModInitializer {
    public static final String MOD_ID = "minecraft-parkour-ai";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static ParkourController controller;

    static ParkourController controller() {
        return controller;
    }

    @Override
    public void onInitializeClient() {
        KeyBindings.register();
        Minecraft mc = Minecraft.getInstance();
        controller = new ParkourController(mc);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (controller != null) {
                controller.tick();
            }
        });
        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
            (graphics, tickCounter) -> {
                if (controller != null) {
                    HudRenderer.render(graphics, controller);
                }
            }
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (controller != null) {
                controller.onDisconnect();
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (controller != null) {
                controller.onClientStopping();
            }
        });
        LOGGER.info("Minecraft Parkour AI loaded. K=start/stop, L=pause, H=HUD, J=statistics, G=training mode.");
    }
}

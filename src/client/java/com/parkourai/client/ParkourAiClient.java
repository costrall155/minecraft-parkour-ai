package com.parkourai.client;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ParkourAiClient implements ClientModInitializer {
    public static final String MOD_ID = "minecraft-parkour-ai";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("Minecraft Parkour AI loaded (inactive).");
    }
}

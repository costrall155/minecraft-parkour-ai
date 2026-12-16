package com.parkourai.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

final class KeyBindings {
    static KeyMapping.Category category;
    static KeyMapping startStop;
    static KeyMapping pause;
    static KeyMapping hud;
    static KeyMapping stats;
    static KeyMapping training;

    private KeyBindings() {
    }

    static void register() {
        category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ParkourAiClient.MOD_ID, "controls"));
        startStop = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.minecraft-parkour-ai.start",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            category
        ));
        pause = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.minecraft-parkour-ai.pause",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_L,
            category
        ));
        hud = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.minecraft-parkour-ai.hud",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            category
        ));
        stats = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.minecraft-parkour-ai.stats",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            category
        ));
        training = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.minecraft-parkour-ai.training",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            category
        ));
    }
}

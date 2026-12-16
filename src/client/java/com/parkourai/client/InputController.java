package com.parkourai.client;

import com.parkourai.core.control.ControlOutput;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

final class InputController {
    private final Minecraft mc;
    private final Set<KeyMapping> owned = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean active;

    InputController(Minecraft mc) {
        this.mc = mc;
    }

    boolean isActive() {
        return active;
    }

    void apply(ControlOutput output) {
        if (output == null) {
            releaseOwned();
            return;
        }
        active = true;
        // The bot owns the movement keys while it runs. When it is inactive,
        // it never touches these mappings, so normal player controls keep working.
        force(mc.options.keyUp, output.forward());
        force(mc.options.keyDown, output.backward());
        force(mc.options.keyLeft, output.left());
        force(mc.options.keyRight, output.right());
        force(mc.options.keyJump, output.jump());
        force(mc.options.keySprint, output.sprint());
        force(mc.options.keyShift, output.sneak());
    }

    private void force(KeyMapping mapping, boolean down) {
        if (mapping == null) {
            return;
        }
        mapping.setDown(down);
        owned.add(mapping);
    }

    void releaseOwned() {
        if (!active && owned.isEmpty()) {
            return;
        }
        boolean hadSprint = mc.options.keySprint != null && owned.contains(mc.options.keySprint);
        for (KeyMapping mapping : owned) {
            if (mapping != null) {
                mapping.setDown(false);
            }
        }
        owned.clear();
        active = false;
        LocalPlayer player = mc.player;
        if (hadSprint && player != null && player.isSprinting()) {
            player.setSprinting(false);
        }
    }
}

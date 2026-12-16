package com.parkourai.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

final class HudRenderer {
    private HudRenderer() {
    }

    static void render(GuiGraphics graphics, ParkourController controller) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !controller.isHudVisible()) {
            return;
        }
        List<String> lines = controller.hudLines();
        if (lines.isEmpty()) {
            return;
        }
        int x = 6;
        int y = 6;
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, mc.font.width(line));
        }
        graphics.fill(x - 3, y - 3, x + width + 4, y + lines.size() * 10 + 3, 0x66000000);
        int row = y;
        for (int i = 0; i < lines.size(); i++) {
            int color = i == 0 ? 0xFFFFFF : (i == lines.size() - 1 ? 0x88FFAA : 0xDDDDDD);
            graphics.drawString(mc.font, lines.get(i), x, row, color, true);
            row += 10;
        }
    }
}

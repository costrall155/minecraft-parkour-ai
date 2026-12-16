package com.parkourai.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

final class StatsScreen extends Screen {
    private static final int LINE_HEIGHT = 10;
    private final ParkourController controller;

    StatsScreen(ParkourController controller) {
        super(Component.literal("Minecraft Parkour AI Statistics"));
        this.controller = controller;
    }

    @Override
    protected void init() {
        int center = this.width / 2;
        int y = this.height - 52;
        int buttonWidth = 96;
        int gap = 4;
        int rowWidth = buttonWidth * 4 + gap * 3;
        int x = center - rowWidth / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Back"), button -> this.onClose())
            .bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        this.addRenderableWidget(Button.builder(Component.literal("Backup now"), button -> controller.requestBackup())
            .bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        this.addRenderableWidget(Button.builder(Component.literal("Restore latest"), button -> controller.requestRestoreLatest())
            .bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        this.addRenderableWidget(Button.builder(Component.literal("Clean unverified"), button -> controller.requestCleanup())
            .bounds(x, y, buttonWidth, 20).build());

        int secondWidth = buttonWidth * 2 + gap;
        int secondX = center - secondWidth / 2;
        int secondY = y + 24;
        this.addRenderableWidget(Button.builder(Component.literal("Cycle profile"), button -> controller.cycleProfile())
            .bounds(secondX, secondY, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Toggle training"), button -> controller.toggleTrainingModeFromScreen())
            .bounds(secondX + buttonWidth + gap, secondY, buttonWidth, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
        int x = 16;
        int y = 26;
        int maxY = this.height - 60;
        List<String> lines = controller.statsLines();
        for (String line : lines) {
            if (y > maxY) {
                break;
            }
            graphics.drawString(this.font, line, x, y, 0xDDDDDD, true);
            y += LINE_HEIGHT;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(null);
    }
}

package dev.corelix.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** 1.20.1: Screen.render не рисует фон, без этого поверх виден предыдущий кадр. */
final class Backdrop {
    private Backdrop() {
    }

    static void draw(Screen screen, GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        screen.renderBackground(g);
    }
}

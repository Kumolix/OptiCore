package dev.corelix.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** Фон экрана. На большинстве версий Screen.render рисует его сам; на 1.20.1 нет (см. compat/bg-1201). */
final class Backdrop {
    private Backdrop() {
    }

    static void draw(Screen screen, GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }
}

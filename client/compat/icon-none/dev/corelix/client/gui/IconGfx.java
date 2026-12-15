package dev.corelix.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Заглушка: иконки на экране модов для этой версии пока не рисуются (API текстур другой). */
final class IconGfx {
    private IconGfx() {}

    static ResourceLocation register(Minecraft mc, String id, byte[] png) {
        return null;
    }

    static void draw(GuiGraphics g, ResourceLocation loc, int x, int y, int size) {}
}

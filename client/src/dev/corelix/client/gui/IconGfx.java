package dev.corelix.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.RenderType;

/** Иконки модов на экране «Моды». API текстур и blit различается между версиями Minecraft, поэтому класс подменяется наложением. */
final class IconGfx {
    private IconGfx() {}

    static ResourceLocation register(Minecraft mc, String id, byte[] png) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            ResourceLocation loc = ResourceLocation.fromNamespaceAndPath("corelix", "icon/" + id);
            mc.getTextureManager().register(loc, new DynamicTexture(img));
            return loc;
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    static void draw(GuiGraphics g, ResourceLocation loc, int x, int y, int size) {
        g.blit(RenderType::guiTextured, loc, x, y, 0, 0, size, size, size, size);
    }
}

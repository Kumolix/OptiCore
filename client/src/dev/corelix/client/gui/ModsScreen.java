package dev.corelix.client.gui;

import dev.corelix.api.Corelix;
import dev.corelix.api.Mods;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Экран «Моды»: версия Corelix и список загруженных модов. */
public final class ModsScreen extends Screen {
    private static final int ICON = 12;
    /** Текстуры иконок по id мода; null значит, что иконки нет или она не читается. */
    private static final Map<String, ResourceLocation> ICONS = new HashMap<>();
    private final Screen parent;

    public ModsScreen(Screen parent) {
        super(Component.literal("Corelix"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Corelix settings"),
                b -> this.minecraft.setScreen(new SettingsScreen(this)))
                .bounds(this.width / 2 - 100, this.height - 52, 200, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    private ResourceLocation icon(Mods.Info m) {
        if (ICONS.containsKey(m.id())) {
            return ICONS.get(m.id());
        }
        ResourceLocation loc = m.icon() == null ? null
                : IconGfx.register(this.minecraft, m.id().replaceAll("[^a-z0-9_-]", "_"), m.icon());
        ICONS.put(m.id(), loc);
        return loc;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Backdrop.draw(this, g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, Component.literal("Corelix " + Corelix.version()), this.width / 2, 14, 0xFF55FF55);
        g.drawCenteredString(this.font, Component.literal(Mods.loaded().size() + " mods"), this.width / 2, 28, 0xFFA0A0A0);
        int y = 48;
        int left = this.width / 2 - 110;
        for (Mods.Info m : Mods.loaded()) {
            if (y > this.height - 60) {
                g.drawString(this.font, "...", left, y, 0xFFA0A0A0);
                break;
            }
            ResourceLocation ic = icon(m);
            if (ic != null) {
                IconGfx.draw(g, ic, left, y - 2, ICON);
            }
            g.drawString(this.font, m.name(), left + ICON + 4, y, 0xFFFFFFFF);
            String v = m.version();
            g.drawString(this.font, v, this.width / 2 + 110 - this.font.width(v), y, 0xFFA0A0A0);
            y += 16;
        }
    }
}

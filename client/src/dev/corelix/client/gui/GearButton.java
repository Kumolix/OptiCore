package dev.corelix.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Квадратная кнопка 20x20 в стиле ванильных кнопок с иконкой шестерёнки, нарисованной пикселями (без текстур). */
public final class GearButton extends Button {
    // 11x11: X это тело шестерёнки и зубцы, точки это отверстие
    private static final String[] ICON = {
            "....XXX....",
            "..X.XXX.X..",
            ".XXXXXXXXX.",
            "..XXX.XXX..",
            "XXXX...XXXX",
            "XXXX...XXXX",
            "XXXX...XXXX",
            "..XXX.XXX..",
            ".XXXXXXXXX.",
            "..X.XXX.X..",
            "....XXX....",
    };

    public GearButton(int x, int y, OnPress onPress, Component tooltip) {
        super(x, y, 20, 20, Component.empty(), onPress, DEFAULT_NARRATION);
        setTooltip(Tooltip.create(tooltip));
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(g, mouseX, mouseY, partialTick);
        int color = this.active ? (isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFE0E0E0) : 0xFFA0A0A0;
        int x0 = getX() + (getWidth() - 11) / 2;
        int y0 = getY() + (getHeight() - 11) / 2;
        // тень на пиксель вправо-вниз, как у ванильного текста
        for (int pass = 0; pass < 2; pass++) {
            int c = pass == 0 ? 0xFF383838 : color;
            int o = pass == 0 ? 1 : 0;
            for (int r = 0; r < 11; r++) {
                String row = ICON[r];
                for (int cx = 0; cx < 11; cx++) {
                    if (row.charAt(cx) == 'X') {
                        g.fill(x0 + cx + o, y0 + r + o, x0 + cx + o + 1, y0 + r + o + 1, c);
                    }
                }
            }
        }
    }
}

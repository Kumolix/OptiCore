package dev.corelix.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;

/** Шестерёнка 11x11, нарисованная пикселями поверх кнопки 20x20 (сама кнопка без подписи). */
public final class GearIcon {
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

    private GearIcon() {
    }

    public static void draw(PoseStack ps, int bx, int by, boolean hover) {
        int color = hover ? 0xFFFFFFA0 : 0xFFE0E0E0;
        int x0 = bx + 5;
        int y0 = by + 5;
        for (int pass = 0; pass < 2; pass++) {
            int c = pass == 0 ? 0xFF383838 : color;
            int o = pass == 0 ? 1 : 0;
            for (int r = 0; r < 11; r++) {
                for (int cx = 0; cx < 11; cx++) {
                    if (ICON[r].charAt(cx) == 'X') {
                        GuiComponent.fill(ps, x0 + cx + o, y0 + r + o, x0 + cx + o + 1, y0 + r + o + 1, c);
                    }
                }
            }
        }
    }
}

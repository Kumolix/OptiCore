package dev.corelix.client.gui;

import dev.corelix.core.CoreConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Настройки Corelix. Выгрузка чанков применяется сразу, остальное после перезапуска игры. */
public final class SettingsScreen extends Screen {
    private static final String[] DELAYS = {"0", "2", "5", "10", "30"};
    private static final String[] BUDGETS = {"1", "2", "4", "8"};

    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Corelix"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CoreConfig cfg = CoreConfig.current();
        int x = this.width / 2 - 100;
        int y = this.height / 6 + 24;
        if (cfg == null) {
            addRenderableWidget(Button.builder(Component.literal("Corelix core is not loaded"), b -> {})
                    .bounds(x, y, 200, 20).build()).active = false;
        } else {
            addCycle(cfg, x, y, "chunk.unload.delay", "5", DELAYS, v -> v.equals("0")
                    ? "Chunk unload delay: off" : "Chunk unload delay: " + v + " s",
                    "How long an unneeded chunk stays in memory before it is unloaded. Chunks needed again meanwhile are not reloaded.");
            addCycle(cfg, x, y + 24, "chunk.unload.budget", "2", BUDGETS, v -> "Unloads per tick: " + v,
                    "How many chunks are unloaded per tick once the delay is over. Lower is smoother.");
            addCycle(cfg, x, y + 48, "profiler", "true", new String[] {"true", "false"},
                    v -> "Profiler: " + (v.equals("true") ? "ON" : "OFF"),
                    "Writes frame, GC and allocation statistics to the log. Takes effect after restart.");
            Button lod = addRenderableWidget(Button.builder(Component.literal("LOD: in development"), b -> {})
                    .bounds(x, y + 72, 200, 20)
                    .tooltip(Tooltip.create(Component.literal("Distant chunks in a simplified form. Not implemented yet.")))
                    .build());
            lod.active = false;
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(x, this.height - 28, 200, 20).build());
    }

    private void addCycle(CoreConfig cfg, int x, int y, String key, String def, String[] values,
            java.util.function.Function<String, String> label, String hint) {
        Button b = addRenderableWidget(Button.builder(Component.literal(label.apply(normalize(cfg.get(key, def)))), btn -> {
            String cur = normalize(cfg.get(key, def));
            int i = 0;
            for (int k = 0; k < values.length; k++) {
                if (values[k].equals(cur)) {
                    i = k;
                }
            }
            String next = values[(i + 1) % values.length];
            cfg.set(key, next);
            btn.setMessage(Component.literal(label.apply(next)));
        }).bounds(x, y, 200, 20).tooltip(Tooltip.create(Component.literal(hint))).build());
    }

    private static String normalize(String v) {
        // "5.0" и "5" одно и то же
        try {
            double d = Double.parseDouble(v);
            return d == Math.floor(d) ? Long.toString((long) d) : v;
        } catch (NumberFormatException e) {
            return v;
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, Component.literal("Corelix settings"), this.width / 2, 14, 0xFF55FF55);
    }
}

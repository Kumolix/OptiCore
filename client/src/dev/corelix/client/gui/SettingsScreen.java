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
        int top = 34;
        if (cfg == null) {
            addRenderableWidget(Button.builder(Component.literal("Corelix core is not loaded"), b -> {})
                    .bounds(this.width / 2 - 100, top, 200, 20).build()).active = false;
        } else {
            // две колонки по 150: на телефоне высота экрана мала
            addCycle(cfg, 0, top, "chunk.unload.delay", "5", DELAYS, v -> v.equals("0")
                    ? "Unload delay: off" : "Unload delay: " + v + " s",
                    "How long an unneeded chunk stays in memory before it is unloaded. Chunks needed again meanwhile are not reloaded.");
            addCycle(cfg, 1, top, "chunk.unload.budget", "2", BUDGETS, v -> "Unloads/tick: " + v,
                    "How many chunks are unloaded per tick once the delay is over. Lower is smoother.");
            addCycle(cfg, 0, top + 24, "simulation.distance.max", "auto", new String[] {"auto", "0", "6", "8", "10"},
                    v -> "Sim. cap: " + (v.equals("auto") ? "auto" : v.equals("0") ? "off" : v),
                    "Caps how far entities and mobs are simulated by the integrated server. Applies when joining a world.");
            addCycle(cfg, 1, top + 24, "worker.threads", "auto", new String[] {"auto", "0", "2", "3", "4", "6", "8"},
                    v -> "Workers: " + (v.equals("auto") ? "auto" : v.equals("0") ? "default" : v),
                    "Background threads for world generation and meshing. Fewer means smoother GC, slower loading. Restart required.");
            addCycle(cfg, 0, top + 48, "profiler", "true", new String[] {"true", "false"},
                    v -> "Profiler: " + (v.equals("true") ? "ON" : "OFF"),
                    "Writes frame, GC and allocation statistics to the log. Takes effect after restart.");
            addCycle(cfg, 0, top + 72, "crash.assistant", "true", new String[] {"true", "false"},
                    v -> "Crash assistant: " + (v.equals("true") ? "ON" : "OFF"),
                    "On a crash, prints the likely cause to the log and saves crash-reports/corelix-last-crash.txt. Restart required.");
            addCycle(cfg, 1, top + 72, "culling.entities", "true", new String[] {"true", "false"},
                    v -> "Entity culling: " + (v.equals("true") ? "ON" : "OFF"),
                    "Does not draw entities hidden behind solid blocks. Takes effect immediately.");
            if (!dev.corelix.client.CorelixClient.LITE) {
            addCycle(cfg, 1, top + 48, "lod.percent", "off", dev.corelix.core.LodSettings.VALUES,
                    v -> "LOD: " + (v.equals("off") ? "OFF" : v + "% (" + dev.corelix.core.LodSettings.lodChunks(
                            dev.corelix.core.LodSettings.parse(v)) + "/" + dev.corelix.core.LodSettings.total() + ")"),
                    "Distant terrain in a simplified form. The percent is the share of 32 chunks drawn as LOD, the rest are real chunks. Overworld only. Rejoin the world after changing.");
            addCycle(cfg, 1, top + 96, "lod.detail", "standard", new String[] {"standard", "high"},
                    v -> "LOD detail: " + (v.equals("high") ? "2x2" : "4x4") + " blocks",
                    "Size of one LOD cell. 2x2 looks sharper but uses 4x the memory and sampling. Restart required.");
            }
            addCycle(cfg, 0, dev.corelix.client.CorelixClient.LITE ? top + 96 : top + 120, "mobai.throttle", "true", new String[] {"true", "false"},
                    v -> "Far mob AI: " + (v.equals("true") ? "THROTTLED" : "FULL"),
                    "Mobs in the far half of the draw distance think every 4 ticks, beyond it every 16. Mobs with a target are not affected.");
            if (!dev.corelix.client.CorelixClient.LITE) {
            addCycle(cfg, 0, top + 96, "lod.total", "32", dev.corelix.core.LodSettings.TOTALS,
                    v -> "Total distance: " + v,
                    "Full view distance in chunks (real + LOD), up to 120. Needs LOD enabled. Farther chunks are drawn more coarsely. Rejoin the world after changing.");
            }
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    private void addCycle(CoreConfig cfg, int col, int y, String key, String def, String[] values,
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
        }).bounds(this.width / 2 + (col == 0 ? -155 : 5), y, 150, 20).tooltip(Tooltip.create(Component.literal(hint))).build());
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
        Backdrop.draw(this, g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, Component.literal("Corelix settings"), this.width / 2, 14, 0xFF55FF55);
    }
}

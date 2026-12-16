package dev.corelix.client.gui;

import dev.corelix.api.Mods;
import dev.corelix.core.CoreConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

/** Настройки Corelix и список модов для старых версий Minecraft (один экран; интерфейс собран из кнопок ванильного API этой версии). */
public final class CorelixScreen extends Screen {
    private final Screen parent;

    public CorelixScreen(Screen parent) {
        super(Component.literal("Corelix"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CoreConfig cfg = CoreConfig.current();
        int top = 34;
        if (cfg == null) {
            Button b = add(this.width / 2 - 100, top, 200, 20, "Corelix core is not loaded", x -> {});
            b.active = false;
        } else {
            cycle(cfg, top, "mobai.throttle", "true", "Far mob AI: ", "THROTTLED", "FULL");
            cycle(cfg, top + 24, "profiler", "true", "Profiler: ", "ON", "OFF");
            cycle(cfg, top + 48, "crash.assistant", "true", "Crash assistant: ", "ON", "OFF");
        }
        add(this.width / 2 - 100, this.height - 28, 200, 20, "Done", x -> onClose());
    }

    private Button add(int x, int y, int w, int h, String t, Button.OnPress a) {
        return this.addRenderableWidget(Button.builder(Component.literal(t), a).bounds(x, y, w, h).build());
    }

    private static void msg(Button b, String t) {
        b.setMessage(Component.literal(t));
    }

    private void cycle(CoreConfig cfg, int y, String key, String def, String prefix, String on, String off) {
        boolean cur = Boolean.parseBoolean(cfg.get(key, def));
        add(this.width / 2 - 100, y, 200, 20, prefix + (cur ? on : off), btn -> {
            boolean next = !Boolean.parseBoolean(cfg.get(key, def));
            cfg.set(key, Boolean.toString(next));
            msg(btn, prefix + (next ? on : off));
        });
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(PoseStack ps, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(ps);
        drawCenteredString(ps, this.font, "Corelix settings", this.width / 2, 14, 0x55FF55);
        int y = 34 + 3 * 24 + 6;
        drawString(ps, this.font, "Mods:", this.width / 2 - 100, y, 0xAAAAAA);
        List<Mods.Info> mods = Mods.loaded();
        for (int i = 0; i < mods.size() && y + 12 * (i + 1) < this.height - 34; i++) {
            Mods.Info m = mods.get(i);
            drawString(ps, this.font, m.name() + " " + m.version(), this.width / 2 - 90, y + 12 * (i + 1), 0xFFFFFF);
        }
        super.render(ps, mouseX, mouseY, partialTick);
    }
}

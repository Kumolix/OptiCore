package dev.corelix.client.mixin;

import dev.corelix.client.CorelixClient;
import dev.corelix.client.gui.GearIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.corelix.client.gui.SettingsScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Подпись Corelix в левом верхнем углу главного меню. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    @Unique private int corelix$gx = -100;
    @Unique private int corelix$gy = -100;

    protected TitleScreenMixin() {
        super(Component.empty());
    }

    /** Кнопка настроек Corelix между «Options» и «Quit Game»: обе соседние кнопки чуть уже. */
    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addSettings(CallbackInfo ci) {
        AbstractWidget options = corelix$find("menu.options");
        AbstractWidget quit = corelix$find("menu.quit");
        if (options == null || quit == null || options.getY() != quit.getY()) {
            return;
        }
        int gap = quit.getX() - (options.getX() + options.getWidth());
        int cut = (20 + gap * 2 - gap) / 2 + 1; // сколько отнять у каждой кнопки, чтобы поместились 20 px и два зазора
        options.setWidth(options.getWidth() - cut);
        quit.setX(quit.getX() + cut);
        quit.setWidth(quit.getWidth() - cut);
        int gx = options.getX() + options.getWidth() + gap;
        Button gear = addRenderableWidget(Button.builder(Component.empty(),
                b -> this.minecraft.setScreen(new SettingsScreen(this))).bounds(gx, options.getY(), 20, 20).build());
        // защита от наложения: если на этой версии место занято другой кнопкой, сдвигаем шестерёнку вправо
        for (int pass = 0; pass < 6; pass++) {
            boolean moved = false;
            for (GuiEventListener child : this.children()) {
                if (child instanceof AbstractWidget w && w != gear && w != options && w != quit
                        && w.getX() < gear.getX() + 20 && w.getX() + w.getWidth() > gear.getX()
                        && w.getY() < gear.getY() + 20 && w.getY() + w.getHeight() > gear.getY()) {
                    gear.setX(w.getX() + w.getWidth() + 4);
                    moved = true;
                }
            }
            if (!moved) {
                break;
            }
        }
        corelix$gx = gear.getX();
        corelix$gy = gear.getY();
    }

    private AbstractWidget corelix$find(String key) {
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget w && w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) {
                return w;
            }
        }
        return null;
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void corelix$drawLabel(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        graphics.drawString(Minecraft.getInstance().font, CorelixClient.label(), 4, 4, 0xFF55FF55);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void corelix$drawGear(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        boolean hov = mouseX >= corelix$gx && mouseX < corelix$gx + 20 && mouseY >= corelix$gy && mouseY < corelix$gy + 20;
        GearIcon.draw(graphics, corelix$gx, corelix$gy, hov);
    }
}

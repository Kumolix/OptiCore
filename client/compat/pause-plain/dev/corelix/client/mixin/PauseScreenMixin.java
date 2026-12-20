package dev.corelix.client.mixin;

import dev.corelix.client.gui.GearIcon;
import dev.corelix.client.gui.ModsScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кнопка «Моды» в меню паузы (1.21.9+): обычная кнопка без подписи, шестерёнка рисуется поверх. */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    @Unique private int corelix$gx = -100;
    @Unique private int corelix$gy = -100;

    protected PauseScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addModsButton(CallbackInfo ci) {
        corelix$gx = -100;
        AbstractWidget anchor = null;
        for (String key : new String[] {"menu.sendFeedback", "menu.feedback", "gui.advancements"}) {
            anchor = corelix$find(key);
            if (anchor != null) {
                break;
            }
        }
        if (anchor == null) {
            return;
        }
        corelix$gx = anchor.getX() - 24;
        corelix$gy = anchor.getY();
        addRenderableWidget(Button.builder(Component.empty(), b -> this.minecraft.setScreen(new ModsScreen(this)))
                .bounds(corelix$gx, corelix$gy, 20, 20).tooltip(Tooltip.create(Component.literal("Corelix: mods"))).build());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void corelix$drawGear(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (corelix$gx < 0) {
            return;
        }
        boolean hov = mouseX >= corelix$gx && mouseX < corelix$gx + 20 && mouseY >= corelix$gy && mouseY < corelix$gy + 20;
        GearIcon.draw(graphics, corelix$gx, corelix$gy, hov);
    }

    @Unique
    private AbstractWidget corelix$find(String key) {
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget w && w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) {
                return w;
            }
        }
        return null;
    }
}

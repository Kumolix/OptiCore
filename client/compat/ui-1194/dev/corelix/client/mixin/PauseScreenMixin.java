package dev.corelix.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.corelix.client.gui.CorelixScreen;
import dev.corelix.client.gui.GearIcon;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кнопка Corelix справа от «Назад в игру» в меню паузы (вид для старых версий Minecraft). */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    @Unique private int corelix$gx = -100;
    @Unique private int corelix$gy = -100;

    protected PauseScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addButton(CallbackInfo ci) {
        corelix$gx = -100;
        if (this.children().size() < 4) {
            return; // не меню паузы (например, экран без кнопок)
        }
        int x = this.width / 2 + 106;
        int y = this.height / 4 + 8;
        for (int pass = 0; pass < 6; pass++) {
            boolean moved = false;
            for (GuiEventListener c : this.children()) {
                if (!(c instanceof AbstractWidget)) {
                    continue;
                }
                AbstractWidget w = (AbstractWidget) c;
                if (w.getX() < x + 20 && w.getX() + w.getWidth() > x && w.getY() < y + 20 && w.getY() + 20 > y) {
                    x = w.getX() + w.getWidth() + 4;
                    moved = true;
                }
            }
            if (!moved) {
                break;
            }
        }
        x = Math.min(x, this.width - 22);
        corelix$gx = x;
        corelix$gy = y;
        Button.OnPress press = b -> this.minecraft.setScreen(new CorelixScreen(this));
        this.addRenderableWidget(Button.builder(Component.literal(""), press).bounds(x, y, 20, 20).build());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void corelix$drawGear(PoseStack ps, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (corelix$gx < 0) {
            return;
        }
        boolean hov = mouseX >= corelix$gx && mouseX < corelix$gx + 20 && mouseY >= corelix$gy && mouseY < corelix$gy + 20;
        GearIcon.draw(ps, corelix$gx, corelix$gy, hov);
    }
}

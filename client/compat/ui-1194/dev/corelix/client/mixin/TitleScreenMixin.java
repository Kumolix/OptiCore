package dev.corelix.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.corelix.client.CorelixClient;
import dev.corelix.client.gui.GearIcon;
import dev.corelix.client.gui.CorelixScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кнопка настроек Corelix справа от строки «Options / Quit Game» (вид для старых версий Minecraft). */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    @Unique private int corelix$gx = -100;
    @Unique private int corelix$gy = -100;

    protected TitleScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addSettings(CallbackInfo ci) {
        int x = this.width / 2 + 104;
        int y = this.height / 4 + 48 + 84;
        x = corelix$freeX(x, y);
        corelix$gx = x;
        corelix$gy = y;
        Button.OnPress press = b -> this.minecraft.setScreen(new CorelixScreen(this));
        this.addRenderableWidget(Button.builder(Component.literal(""), press).bounds(x, y, 20, 20).build());
    }

    /** Сдвигает кнопку вправо, пока она не перестанет перекрывать другие кнопки (например, «Доступность» справа от Quit Game). */
    private int corelix$freeX(int x, int y) {
        for (int pass = 0; pass < 6; pass++) {
            boolean moved = false;
            for (GuiEventListener c : this.children()) {
                if (!(c instanceof AbstractWidget)) {
                    continue;
                }
                AbstractWidget w = (AbstractWidget) c;
                int wx = w.getX();
                int wy = w.getY();
                int ww = w.getWidth();
                if (wx < x + 20 && wx + ww > x && wy < y + 20 && wy + 20 > y) {
                    x = wx + ww + 4;
                    moved = true;
                }
            }
            if (!moved) {
                break;
            }
        }
        return Math.min(x, this.width - 22);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void corelix$drawGear(PoseStack ps, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        boolean hov = mouseX >= corelix$gx && mouseX < corelix$gx + 20 && mouseY >= corelix$gy && mouseY < corelix$gy + 20;
        GearIcon.draw(ps, corelix$gx, corelix$gy, hov);
    }
}

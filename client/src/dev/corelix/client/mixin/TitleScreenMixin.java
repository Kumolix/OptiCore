package dev.corelix.client.mixin;

import dev.corelix.client.CorelixClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.corelix.client.gui.GearButton;
import dev.corelix.client.gui.SettingsScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Подпись Corelix в левом верхнем углу главного меню. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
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
        GearButton gear = addRenderableWidget(new GearButton(gx, options.getY(),
                b -> this.minecraft.setScreen(new SettingsScreen(this)), Component.literal("Corelix: настройки")));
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
    }

    /**
     * Нажатие на шестерёнку обрабатывается первым и не доходит до соседних кнопок: на телефоне (Pojav) нажатие
     * на иконку запускало «Quit Game», хотя на ПК всё работало.
     */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void corelix$gearFirst(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        for (GuiEventListener child : this.children()) {
            if (child instanceof GearButton gear && gear.isMouseOver(mouseX, mouseY)) {
                cir.setReturnValue(gear.mouseClicked(mouseX, mouseY, button));
                return;
            }
        }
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
}

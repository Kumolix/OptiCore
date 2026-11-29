package dev.corelix.client.mixin;

import dev.corelix.client.gui.GearButton;
import dev.corelix.client.gui.ModsScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кнопка «Моды» (шестерёнка) в меню паузы: слева от Give Feedback, а если её нет, то от Advancements. */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addModsButton(CallbackInfo ci) {
        AbstractWidget anchor = null;
        for (String key : new String[] {"menu.sendFeedback", "menu.feedback", "gui.advancements"}) {
            anchor = corelix$find(key);
            if (anchor != null) {
                break;
            }
        }
        if (anchor == null) {
            return; // меню паузы без этих кнопок (например, экран «Игра») не трогаем
        }
        int x = anchor.getX() - 24;
        int y = anchor.getY();
        addRenderableWidget(new GearButton(x, y,
                b -> this.minecraft.setScreen(new ModsScreen(this)), Component.literal("Corelix: mods")));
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
}

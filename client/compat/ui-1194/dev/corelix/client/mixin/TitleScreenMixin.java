package dev.corelix.client.mixin;

import dev.corelix.client.CorelixClient;
import dev.corelix.client.gui.CorelixScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кнопка настроек Corelix справа от строки «Options / Quit Game» (вид для старых версий Minecraft). */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void corelix$addSettings(CallbackInfo ci) {
        int x = this.width / 2 + 104;
        int y = this.height / 4 + 48 + 84;
        Button.OnPress press = b -> this.minecraft.setScreen(new CorelixScreen(this));
        this.addRenderableWidget(Button.builder(Component.literal("C"), press).bounds(x, y, 20, 20).build());
    }
}

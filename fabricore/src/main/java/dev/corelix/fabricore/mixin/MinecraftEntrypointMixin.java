package dev.corelix.fabricore.mixin;

import dev.corelix.fabricore.FabricEntrypoints;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Запускает точки входа Fabric-модов в конце конструктора Minecraft (когда игра уже собрана). */
@Mixin(targets = "net.minecraft.client.Minecraft")
public abstract class MinecraftEntrypointMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void corelix$fabricEntrypoints(CallbackInfo ci) {
        FabricEntrypoints.runClientSide();
    }
}

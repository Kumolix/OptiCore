package dev.corelix.fabricore.mixin;

import dev.corelix.fabricore.FabricEntrypoints;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Запускает "main" Fabric-модов после регистрации ванильного содержимого, но до заморозки реестров:
 * только так моды успевают добавить свои блоки и предметы.
 */
@Mixin(targets = "net.minecraft.core.registries.BuiltInRegistries")
public abstract class RegistryFreezeMixin {
    @Inject(method = "bootStrap()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/registries/BuiltInRegistries;freeze()V"))
    private static void corelix$fabricEarlyMain(CallbackInfo ci) {
        FabricEntrypoints.runMain();
    }
}

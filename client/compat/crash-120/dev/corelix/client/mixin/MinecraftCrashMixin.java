package dev.corelix.client.mixin;

import dev.corelix.core.CrashAssistant;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;

import java.io.File;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Разбор краша клиента (см. CrashAssistant). */
@Mixin(Minecraft.class)
public abstract class MinecraftCrashMixin {
    @Inject(method = "crash", at = @At("HEAD"))
    private static void corelix$onCrash(CrashReport report, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        File gameDirectory = mc == null ? null : mc.gameDirectory;
        CrashAssistant.onCrash(gameDirectory == null ? null : gameDirectory.toPath(), report.getException(), report.getTitle());
    }
}

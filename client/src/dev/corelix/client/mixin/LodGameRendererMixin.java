package dev.corelix.client.mixin;

import dev.corelix.client.lod.LodClient;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.GameRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Туман и дальняя плоскость считаются по полной дальности (настоящие чанки плюс LOD). */
@Mixin(GameRenderer.class)
public abstract class LodGameRendererMixin {
    @Redirect(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I", ordinal = 0))
    private int corelix$farDistance(Options options) {
        return LodClient.far(options.getEffectiveRenderDistance());
    }
}

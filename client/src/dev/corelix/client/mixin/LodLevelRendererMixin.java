package dev.corelix.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.corelix.client.lod.LodClient;
import dev.corelix.client.lod.LodRenderer;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Цвет тумана по полной дальности и сама отрисовка LOD сразу после твёрдого слоя местности. */
@Mixin(LevelRenderer.class)
public abstract class LodLevelRendererMixin {
    @Redirect(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Options;getEffectiveRenderDistance()I", ordinal = 0))
    private int corelix$fogDistance(Options options) {
        return LodClient.far(options.getEffectiveRenderDistance());
    }

    @Inject(method = "renderSectionLayer", at = @At("TAIL"))
    private void corelix$drawLod(RenderType type, double camX, double camY, double camZ, Matrix4f modelView,
            Matrix4f projection, CallbackInfo ci) {
        if (type == RenderType.solid()) {
            LodRenderer.render(camX, camY, camZ, modelView, projection);
        }
    }
}

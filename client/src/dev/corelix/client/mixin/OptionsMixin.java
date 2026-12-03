package dev.corelix.client.mixin;

import dev.corelix.client.lod.LodClient;
import net.minecraft.client.Options;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** С включённым LOD настоящая дальность чанков меньше: остальное дорисовывает LOD. */
@Mixin(Options.class)
public abstract class OptionsMixin {
    @Inject(method = "getEffectiveRenderDistance", at = @At("RETURN"), cancellable = true)
    private void corelix$lodReal(CallbackInfoReturnable<Integer> cir) {
        int vanilla = cir.getReturnValueI();
        int real = LodClient.real(vanilla);
        if (real != vanilla) {
            cir.setReturnValue(real);
        }
    }
}

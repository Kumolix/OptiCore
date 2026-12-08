package dev.corelix.client.mixin;

import dev.corelix.client.lod.LodClient;
import dev.corelix.client.lod.LodSampler;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.server.IntegratedServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** Дальность чанков встроенного сервера следует за LOD, плюс порции сэмплирования дальней поверхности. */
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    @Redirect(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0))
    private Object corelix$viewDistance(OptionInstance<?> option) {
        Object v = option.get();
        if (v instanceof Integer i) {
            return LodClient.real(i);
        }
        return v;
    }

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void corelix$lodSample(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        LodSampler.tick((IntegratedServer) (Object) this, hasTimeLeft);
    }
}

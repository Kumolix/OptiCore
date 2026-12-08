package dev.corelix.client.mixin;

import dev.corelix.core.BiomeMemo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Сглаживание цвета биомов смотрит биом для каждого блока области (25 раз при радиусе 2), а биомы хранятся
 * ячейками 4x4x4. Запоминаем результат на время одного расчёта: итог тот же, поисков в чанке в разы меньше.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "calculateBlockTint", at = @At("HEAD"))
    private void corelix$resetBiomeMemo(BlockPos pos, net.minecraft.world.level.ColorResolver resolver,
            CallbackInfoReturnable<Integer> cir) {
        BiomeMemo.get().reset();
    }

    @SuppressWarnings("unchecked")
    @Redirect(method = "calculateBlockTint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;",
            ordinal = 1))
    private Holder<Biome> corelix$memoBiome(ClientLevel level, BlockPos pos) {
        BiomeMemo m = BiomeMemo.get();
        Object hit = m.find(pos.getX(), pos.getY(), pos.getZ());
        if (hit != null) {
            return (Holder<Biome>) hit;
        }
        Holder<Biome> b = level.getBiome(pos);
        m.put(pos.getX(), pos.getY(), pos.getZ(), b);
        return b;
    }
}

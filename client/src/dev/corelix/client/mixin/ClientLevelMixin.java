package dev.corelix.client.mixin;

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
 * Сглаживание цвета биомов (трава, листва, вода) смотрит биом для каждого блока области (25 раз при радиусе 2),
 * а биомы хранятся ячейками 4x4x4 блока. Запоминаем результат для четырёх ячеек внутри одного расчёта:
 * результат тот же, поисков в чанке в разы меньше (это главная нагрузка потоков построения мешей).
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    private static final class Memo {
        final boolean[] valid = new boolean[4];
        final int[] qx = new int[4];
        final int[] qy = new int[4];
        final int[] qz = new int[4];
        @SuppressWarnings("unchecked")
        final Holder<Biome>[] biome = new Holder[4];
    }

    private static final ThreadLocal<Memo> CORELIX_MEMO = ThreadLocal.withInitial(Memo::new);

    @Inject(method = "calculateBlockTint", at = @At("HEAD"))
    private void corelix$resetBiomeMemo(BlockPos pos, net.minecraft.world.level.ColorResolver resolver,
            CallbackInfoReturnable<Integer> cir) {
        java.util.Arrays.fill(CORELIX_MEMO.get().valid, false);
    }

    @Redirect(method = "calculateBlockTint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;",
            ordinal = 1))
    private Holder<Biome> corelix$memoBiome(ClientLevel level, BlockPos pos) {
        Memo m = CORELIX_MEMO.get();
        int qx = pos.getX() >> 2;
        int qy = pos.getY() >> 2;
        int qz = pos.getZ() >> 2;
        int slot = ((qx & 1) << 1) | (qz & 1);
        if (m.valid[slot] && m.qx[slot] == qx && m.qy[slot] == qy && m.qz[slot] == qz) {
            return m.biome[slot];
        }
        Holder<Biome> b = level.getBiome(pos);
        m.valid[slot] = true;
        m.qx[slot] = qx;
        m.qy[slot] = qy;
        m.qz[slot] = qz;
        m.biome[slot] = b;
        return b;
    }
}

package dev.corelix.client.mixin;

import dev.corelix.core.MobAiThrottle;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Далёкие от игрока мобы думают реже (см. {@link MobAiThrottle}). Мобы с целью, наездниками и на поводке не затрагиваются. */
@Mixin(Mob.class)
public abstract class MobAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void corelix$throttle(CallbackInfo ci) {
        if (!MobAiThrottle.enabled()) {
            return;
        }
        Mob self = (Mob) (Object) this;
        if (!(self.level() instanceof net.minecraft.server.level.ServerLevel level) || self.getTarget() != null
                || self.isVehicle() || self.isPassenger() || self.isLeashed() || self.isNoAi()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return;
        }
        // getEffectiveRenderDistance уже возвращает настоящую дальность с учётом LOD
        int render = mc.options.getEffectiveRenderDistance();
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - self.getX();
            double dz = p.getZ() - self.getZ();
            best = Math.min(best, dx * dx + dz * dz);
        }
        if (best == Double.MAX_VALUE) {
            return;
        }
        int chunks = (int) (Math.sqrt(best) / 16.0);
        if (MobAiThrottle.skip(chunks, render, self.tickCount, self.getId())) {
            ci.cancel();
        }
    }
}

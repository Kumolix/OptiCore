package dev.corelix.client.mixin;

import dev.corelix.core.MobAiThrottle;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Далёкие от игрока мобы думают реже (см. MobAiThrottle). Вариант для старых версий (Java 8, другое API). */
@Mixin(Mob.class)
public abstract class MobAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void corelix$throttle(CallbackInfo ci) {
        if (!MobAiThrottle.enabled()) {
            return;
        }
        Mob self = (Mob) (Object) this;
        Level lv = self.level();
        if (!(lv instanceof ServerLevel) || self.getTarget() != null
                || self.isVehicle() || self.isPassenger() || self.isLeashed() || self.isNoAi()) {
            return;
        }
        ServerLevel level = (ServerLevel) lv;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return;
        }
        int render = mc.options.renderDistance().get();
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

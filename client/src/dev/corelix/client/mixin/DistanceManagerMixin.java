package dev.corelix.client.mixin;

import dev.corelix.core.CorelixCore;
import net.minecraft.server.level.DistanceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Потолок дальности симуляции встроенного сервера (см. simulation.distance.max). */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin {
    @ModifyVariable(method = "updateSimulationDistance", at = @At("HEAD"), argsOnly = true)
    private int corelix$clampSimulation(int distance) {
        return CorelixCore.clampSimulationDistance(distance);
    }
}

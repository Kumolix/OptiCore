package dev.corelix.client.mixin;

import dev.corelix.core.EntityCulling;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Окклюзия сущностей (см. culling.entities): сущность за сплошными блоками не рисуется. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void corelix$occlusion(E entity, Frustum frustum, double camX, double camY, double camZ,
            CallbackInfoReturnable<Boolean> cir) {
        if (!EntityCulling.enabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = entity.level();
        if (level == null || entity == mc.getCameraEntity() || entity == mc.player
                || entity.isCurrentlyGlowing() || entity.isVehicle() || entity.isPassenger()) {
            return;
        }
        AABB b = entity.getBoundingBox();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean visible = EntityCulling.visible(level, (x, y, z) -> {
            pos.set(x, y, z);
            return level.getBlockState(pos).isSolidRender(level, pos);
        }, entity.getId(), camX, camY, camZ, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, System.nanoTime());
        if (!visible) {
            cir.setReturnValue(false);
        }
    }
}

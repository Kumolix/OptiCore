package dev.corelix.client.mixin;

import dev.corelix.core.ChunkUnload;
import dev.corelix.core.UnloadScheduler;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Встроенный сервер: ненужный чанк выгружается через задержку и по несколько штук за тик, а не всей пачкой сразу.
 * Держим чанк в {@code updatingChunkMap} (он уже не доступен игре, ведь уровень тикета выше загруженного), и если его
 * успели запросить снова, он просто возвращается в работу без чтения с диска. При сохранении мира очередь сбрасывается целиком.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow @Final LongSet toDrop;
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> updatingChunkMap;

    @Unique private UnloadScheduler corelix$scheduler;
    @Unique private boolean corelix$flushing;
    @Unique private int corelix$statTick;
    @Unique private int corelix$version;

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void corelix$flushBegin(boolean flush, CallbackInfo ci) {
        corelix$flushing = flush;
    }

    @Inject(method = "saveAllChunks", at = @At("RETURN"))
    private void corelix$flushEnd(boolean flush, CallbackInfo ci) {
        corelix$flushing = false;
    }

    @Inject(method = "processUnloads", at = @At("HEAD"))
    private void corelix$deferUnloads(BooleanSupplier hasMoreTime, CallbackInfo ci) {
        long now = System.nanoTime();
        if (!ChunkUnload.enabled()) {
            // задержку выключили на лету: всё, что ждало в очереди, отдаём игре
            if (corelix$scheduler != null && corelix$scheduler.backlog() > 0) {
                corelix$scheduler.release(now, true, key -> {
                    ChunkHolder holder = updatingChunkMap.get(key);
                    return holder != null && !ChunkLevel.isLoaded(holder.getTicketLevel());
                }, toDrop::add);
            }
            return;
        }
        if (corelix$scheduler == null) {
            corelix$scheduler = ChunkUnload.newScheduler();
            corelix$version = ChunkUnload.version();
        } else if (corelix$version != ChunkUnload.version()) {
            ChunkUnload.apply(corelix$scheduler);
            corelix$version = ChunkUnload.version();
        }
        if (!corelix$flushing) {
            LongIterator it = toDrop.iterator();
            while (it.hasNext()) {
                corelix$scheduler.request(it.nextLong(), now);
                it.remove();
            }
        }
        corelix$scheduler.release(now, corelix$flushing, key -> {
            ChunkHolder holder = updatingChunkMap.get(key);
            return holder != null && !ChunkLevel.isLoaded(holder.getTicketLevel());
        }, toDrop::add);
        if (++corelix$statTick >= 200) {
            corelix$statTick = 0;
            ChunkUnload.report(corelix$scheduler.drainStats());
        }
    }
}

package dev.corelix.core;

import dev.corelix.api.CorelixMod;
import dev.corelix.api.ModContext;
import dev.corelix.api.Platform;

/**
 * Ядро оптимизаций. Здесь собирается всё общее: профиль платформы, пул потоков, мониторинг.
 * Следующие модули (параллельная загрузка ресурсов, чистка памяти, LOD) подключаются отсюда.
 */
public final class CorelixCore implements CorelixMod {
    private static volatile CorelixExecutor executor;
    private static volatile Platform profile;

    @Override
    public void onInit(ModContext ctx) {
        CoreConfig config = CoreConfig.load(ctx);
        Platform platform = config.platform(ctx.platform());
        int threads = config.threads(platform);

        profile = platform;
        executor = new CorelixExecutor(threads);
        SystemInfo.log(ctx);
        ctx.info("profile=" + platform + ", worker threads=" + threads);

        if (System.getProperty("max.bg.threads") == null) {
            int workers = config.workerThreads(platform, Runtime.getRuntime().availableProcessors());
            if (workers > 0) {
                // читается игрой при первом обращении к Util.backgroundExecutor, а мы грузимся раньше игры
                System.setProperty("max.bg.threads", Integer.toString(workers));
                ctx.info("background worker threads limited to " + workers);
            }
        }
        HeapTuning.apply(ctx, config.heapTuning());
        CrashAssistant.configure(config.crashAssistant());
        ChunkUnload.configure(config.chunkUnloadDelaySeconds(), config.chunkUnloadBudget());
        EntityCulling.configure(config.cullingEntities());
        LodSettings.configure(config.lodPercent(), config.lodTotal());
        LodStore.setGrid(config.lodDetail());
        MobAiThrottle.configure(config.mobAiThrottle());
        if (config.profiler()) {
            Profiler.start(ctx, config.profilerIntervalSeconds());
        }
        if (config.gcMonitor()) {
            GcMonitor.start(ctx, config.gcMonitorIntervalSeconds());
        }
    }

    /** Применяет потолок дальности симуляции из конфига к запрошенному значению. */
    public static int clampSimulationDistance(int requested) {
        CoreConfig c = CoreConfig.current();
        Platform p = profile;
        if (c == null || p == null) {
            return requested;
        }
        int max = c.simulationDistanceMax(p);
        return max > 0 ? Math.min(requested, max) : requested;
    }

    /** Общий пул фоновых задач. Доступен после {@link #onInit}. */
    public static CorelixExecutor executor() {
        CorelixExecutor e = executor;
        if (e == null) {
            throw new IllegalStateException("Corelix Core is not initialized yet");
        }
        return e;
    }

    /** Активный профиль оптимизаций (с учётом конфига). */
    public static Platform profile() {
        Platform p = profile;
        if (p == null) {
            throw new IllegalStateException("Corelix Core is not initialized yet");
        }
        return p;
    }
}

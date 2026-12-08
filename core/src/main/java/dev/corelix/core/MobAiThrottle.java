package dev.corelix.core;

/**
 * Реже вызывает ИИ мобов, которые далеко от всех игроков. Расстояние считается в чанках от ближайшего игрока,
 * границей служит настоящая дальность прорисовки R: в ближней половине ИИ каждый тик, в дальней (но ещё
 * прорисованной) половине раз в 4 тика, дальше R (редкие принудительно загруженные чанки) раз в 16.
 * За пределами R при включённом LOD чанков на сервере нет, поэтому там мобов нет вовсе.
 */
public final class MobAiThrottle {
    private static volatile boolean enabled = true;

    private MobAiThrottle() {}

    static void configure(boolean on) {
        enabled = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    /** Раз во сколько тиков моб думает. */
    public static int interval(int chunkDistance, int renderDistance) {
        int near = Math.max(4, renderDistance / 2);
        if (chunkDistance <= near) {
            return 1;
        }
        return chunkDistance <= renderDistance ? 4 : 16;
    }

    /** Нужно ли пропустить ИИ на этом тике (у каждого моба своя фаза по id, чтобы не думали все разом). */
    public static boolean skip(int chunkDistance, int renderDistance, int tickCount, int entityId) {
        int n = interval(chunkDistance, renderDistance);
        return n > 1 && Math.floorMod(tickCount + entityId, n) != 0;
    }
}

package dev.corelix.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Окклюзия сущностей: не рисуем сущность, если от камеры до неё нет прямой видимости
 * (все лучи упираются в полные непрозрачные блоки). Результат кэшируется на несколько кадров.
 * Вызывается только из потока рендера. Логика не зависит от Minecraft: мир приходит через {@link World}.
 */
public final class EntityCulling {
    /** Полный непрозрачный куб в клетке (x, y, z)? Незагруженная клетка = нет. */
    public interface World {
        boolean opaque(int x, int y, int z);
    }

    /** Ближе этого расстояния (в блоках) сущность всегда рисуется. */
    private static final double NEAR = 5.0;
    /** Дальше этого расстояния тест не делаем (там сущность и так мелкая), рисуем как в ванили. */
    private static final double FAR = 96.0;
    /** Как часто пересчитываем видимость одной сущности. */
    private static final long REFRESH_NANOS = 60_000_000L;
    private static final int MAX_CACHE = 8192;
    /** Точки внутри габарита: центр и углы, сжатые к центру. */
    private static final double INSET = 0.85;

    private static volatile boolean enabled = true;
    private static final Map<Integer, State> CACHE = new HashMap<>();
    private static long tested;
    private static long culled;
    private static long total;
    private static Object cacheOwner;

    private static final class State {
        long checkedAt;
        boolean visible = true;
    }

    private EntityCulling() {}

    static void configure(boolean on) {
        enabled = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    /**
     * Нужно ли рисовать сущность.
     *
     * @param owner  объект-владелец кэша (уровень): при смене кэш сбрасывается
     * @param id     идентификатор сущности
     * @param bounds габарит сущности {minX, minY, minZ, maxX, maxY, maxZ}
     */
    public static boolean visible(Object owner, World world, int id, double camX, double camY, double camZ,
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ, long nowNanos) {
        total++;
        if (!enabled) {
            return true;
        }
        double cx = (minX + maxX) * 0.5;
        double cy = (minY + maxY) * 0.5;
        double cz = (minZ + maxZ) * 0.5;
        double dx = cx - camX;
        double dy = cy - camY;
        double dz = cz - camZ;
        double dist2 = dx * dx + dy * dy + dz * dz;
        if (dist2 < NEAR * NEAR || dist2 > FAR * FAR) {
            return true;
        }
        // очень большие сущности (дракон, гиганты) видны и частью тела
        if (maxX - minX > 6 || maxY - minY > 6 || maxZ - minZ > 6) {
            return true;
        }
        if (cacheOwner != owner) {
            CACHE.clear();
            cacheOwner = owner;
        }
        State s = CACHE.get(id);
        if (s != null && nowNanos - s.checkedAt < REFRESH_NANOS) {
            if (!s.visible) {
                culled++;
            }
            return s.visible;
        }
        if (s == null) {
            if (CACHE.size() >= MAX_CACHE) {
                CACHE.clear();
            }
            s = new State();
            CACHE.put(id, s);
        }
        s.checkedAt = nowNanos;
        tested++;
        s.visible = anyPointVisible(world, camX, camY, camZ, cx, cy, cz,
                (maxX - minX) * 0.5 * INSET, (maxY - minY) * 0.5 * INSET, (maxZ - minZ) * 0.5 * INSET);
        if (!s.visible) {
            culled++;
        }
        return s.visible;
    }

    private static boolean anyPointVisible(World w, double ox, double oy, double oz,
            double cx, double cy, double cz, double hx, double hy, double hz) {
        if (clear(w, ox, oy, oz, cx, cy, cz)) {
            return true;
        }
        for (int i = 0; i < 8; i++) {
            double px = cx + ((i & 1) == 0 ? -hx : hx);
            double py = cy + ((i & 2) == 0 ? -hy : hy);
            double pz = cz + ((i & 4) == 0 ? -hz : hz);
            if (clear(w, ox, oy, oz, px, py, pz)) {
                return true;
            }
        }
        return false;
    }

    /** Свободна ли линия от (ox,oy,oz) до (tx,ty,tz): обход клеток по Амануэйду-Ву. Клетки начала и конца не считаются. */
    static boolean clear(World w, double ox, double oy, double oz, double tx, double ty, double tz) {
        double dx = tx - ox;
        double dy = ty - oy;
        double dz = tz - oz;
        int x = (int) Math.floor(ox);
        int y = (int) Math.floor(oy);
        int z = (int) Math.floor(oz);
        int ex = (int) Math.floor(tx);
        int ey = (int) Math.floor(ty);
        int ez = (int) Math.floor(tz);
        int sx = dx > 0 ? 1 : -1;
        int sy = dy > 0 ? 1 : -1;
        int sz = dz > 0 ? 1 : -1;
        double tMaxX = dx == 0 ? Double.POSITIVE_INFINITY : ((dx > 0 ? x + 1 - ox : ox - x) / Math.abs(dx));
        double tMaxY = dy == 0 ? Double.POSITIVE_INFINITY : ((dy > 0 ? y + 1 - oy : oy - y) / Math.abs(dy));
        double tMaxZ = dz == 0 ? Double.POSITIVE_INFINITY : ((dz > 0 ? z + 1 - oz : oz - z) / Math.abs(dz));
        double tDx = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double tDy = dy == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
        double tDz = dz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        int steps = Math.abs(ex - x) + Math.abs(ey - y) + Math.abs(ez - z);
        for (int i = 0; i < steps; i++) {
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += sx;
                tMaxX += tDx;
            } else if (tMaxY < tMaxZ) {
                y += sy;
                tMaxY += tDy;
            } else {
                z += sz;
                tMaxZ += tDz;
            }
            if (x == ex && y == ey && z == ez) {
                return true;
            }
            if (w.opaque(x, y, z)) {
                return false;
            }
        }
        return true;
    }

    /** Строка для профайлера: сколько сущностей проверено и скрыто за период. */
    static String reportAndReset() {
        if (!enabled || total == 0) {
            return "";
        }
        String s = " | cull " + culled + "/" + total + " ents (tests " + tested + ")";
        total = 0;
        culled = 0;
        tested = 0;
        return s;
    }
}

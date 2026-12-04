package dev.corelix.core;

/**
 * Приводит яркие цвета карты и биомов к виду реальной местности: настоящая трава на текстуре заметно темнее и спокойнее.
 */
public final class LodColors {
    private static final float LAND = 0.62f;
    private static final float SNOW = 0.92f;
    /** Спокойный цвет воды для дальних участков. */
    public static final int WATER = 0x2F5FA0;

    private LodColors() {}

    public static int tone(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        if (Math.min(r, Math.min(g, b)) >= 0xD8) {
            return scale(r, g, b, SNOW);
        }
        // немного приглушаем насыщенность
        float luma = 0.3f * r + 0.59f * g + 0.11f * b;
        r = Math.round(r * 0.75f + luma * 0.25f);
        g = Math.round(g * 0.75f + luma * 0.25f);
        b = Math.round(b * 0.75f + luma * 0.25f);
        return scale(r, g, b, LAND);
    }

    /** Лёгкая детерминированная пестрота ±3% по координате, чтобы далёкая местность не была плоской заливкой. */
    public static int jitter(int rgb, int x, int z) {
        int h = x * 73856093 ^ z * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        float k = 0.97f + ((h & 0xFF) / 255f) * 0.06f;
        return scale((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, k);
    }

    /** Крона дерева сверху темнее и холоднее травы. */
    public static int canopy(int foliageRgb) {
        return scale((foliageRgb >> 16) & 0xFF, (foliageRgb >> 8) & 0xFF, foliageRgb & 0xFF, 0.52f);
    }

    /** Вероятность (в процентах) того, что колонка сверху покрыта кроной, для биомов-лесов. */
    public static boolean treeAt(int x, int z, int percent) {
        int h = x * 83492791 ^ z * 668265263;
        h ^= h >>> 16;
        h *= 0x45d9f3b;
        h ^= h >>> 16;
        return Math.floorMod(h, 100) < percent;
    }

    /** Смесь двух цветов: t=0 первый, t=1 второй. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int scale(int r, int g, int b, float k) {
        return (Math.min(255, Math.round(r * k)) << 16) | (Math.min(255, Math.round(g * k)) << 8) | Math.min(255, Math.round(b * k));
    }
}

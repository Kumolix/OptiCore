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

    private static int scale(int r, int g, int b, float k) {
        return (Math.min(255, Math.round(r * k)) << 16) | (Math.min(255, Math.round(g * k)) << 8) | Math.min(255, Math.round(b * k));
    }
}

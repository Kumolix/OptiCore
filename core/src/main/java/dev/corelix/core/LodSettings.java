package dev.corelix.core;

/**
 * Настройка LOD: какая доля дальности отдана упрощённой отрисовке.
 * Полная дальность всегда {@link #TOTAL} чанков; сколько из них настоящие, зависит от выбранного процента.
 */
public final class LodSettings {
    /** Полная дальность в чанках (настоящие + LOD). */
    public static final int TOTAL = 32;
    /** Значения для кнопки в настройках. */
    public static final String[] VALUES = {"off", "10", "25", "50", "75", "90"};

    private static volatile int percent;

    private LodSettings() {}

    static void configure(String value) {
        percent = parse(value);
    }

    public static int parse(String value) {
        if (value == null) {
            return 0;
        }
        switch (value.trim().toLowerCase()) {
            case "10": return 10;
            case "25": return 25;
            case "50": return 50;
            case "75": return 75;
            case "90": return 90;
            default: return 0;
        }
    }

    /** 0 = выключено. */
    public static int percent() {
        return percent;
    }

    /** Сколько чанков из {@link #TOTAL} рисуется как LOD для процента. 90% это 30 из 32. */
    public static int lodChunks(int pct) {
        switch (pct) {
            case 10: return 3;
            case 25: return 8;
            case 50: return 16;
            case 75: return 24;
            case 90: return 30;
            default: return 0;
        }
    }

    /** Дальность настоящих чанков при выбранном проценте (при выключенном LOD это полная дальность). */
    public static int realDistance(int pct) {
        return TOTAL - lodChunks(pct);
    }

    public static int realDistance() {
        return realDistance(percent);
    }
}

package dev.corelix.core;

/**
 * Настройка LOD: какая доля дальности отдана упрощённой отрисовке.
 * Полная дальность всегда {@link #total()} чанков; сколько из них настоящие, зависит от выбранного процента.
 */
public final class LodSettings {
    /** Допустимые полные дальности в чанках (настоящие + LOD). */
    public static final String[] TOTALS = {"32", "48", "64", "96", "120"};
    /** Значения для кнопки в настройках. */
    public static final String[] VALUES = {"off", "10", "25", "50", "75", "90"};

    private static volatile int percent;
    private static volatile int total = 32;

    private LodSettings() {}

    static void configure(String value, String totalValue) {
        percent = parse(value);
        total = parseTotal(totalValue);
    }

    public static int parseTotal(String value) {
        try {
            int v = Integer.parseInt(value == null ? "32" : value.trim());
            return Math.max(32, Math.min(120, v));
        } catch (NumberFormatException e) {
            return 32;
        }
    }

    /** Полная дальность в чанках (настоящие + LOD). */
    public static int total() {
        return total;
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

    /** Сколько чанков полной дальности рисуется как LOD для процента. На 32 чанках 90% это 30, на других дальностях доли те же. */
    public static int lodChunks(int pct) {
        int base;
        switch (pct) {
            case 10: base = 3; break;
            case 25: base = 8; break;
            case 50: base = 16; break;
            case 75: base = 24; break;
            case 90: base = 30; break;
            default: return 0;
        }
        return Math.round(total * base / 32f);
    }

    /** Дальность настоящих чанков при выбранном проценте (при выключенном LOD это полная дальность). */
    public static int realDistance(int pct) {
        return total - lodChunks(pct);
    }

    public static int realDistance() {
        return realDistance(percent);
    }
}

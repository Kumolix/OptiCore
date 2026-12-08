package dev.corelix.core;

/**
 * Память на один расчёт цвета биома: биомы лежат ячейками 4x4x4 блока, внутри области сглаживания их не больше четырёх.
 * Один экземпляр на поток (классы миксинов нельзя использовать как вложенные типы, поэтому класс здесь).
 */
public final class BiomeMemo {
    private static final ThreadLocal<BiomeMemo> LOCAL = ThreadLocal.withInitial(BiomeMemo::new);

    private final boolean[] valid = new boolean[4];
    private final int[] qx = new int[4];
    private final int[] qy = new int[4];
    private final int[] qz = new int[4];
    private final Object[] value = new Object[4];

    private BiomeMemo() {}

    public static BiomeMemo get() {
        return LOCAL.get();
    }

    public void reset() {
        java.util.Arrays.fill(valid, false);
        java.util.Arrays.fill(value, null);
    }

    /** Запомненное значение для ячейки блока (x, y, z) или null. */
    public Object find(int x, int y, int z) {
        int cx = x >> 2;
        int cy = y >> 2;
        int cz = z >> 2;
        int s = ((cx & 1) << 1) | (cz & 1);
        return valid[s] && qx[s] == cx && qy[s] == cy && qz[s] == cz ? value[s] : null;
    }

    public void put(int x, int y, int z, Object v) {
        int cx = x >> 2;
        int cy = y >> 2;
        int cz = z >> 2;
        int s = ((cx & 1) << 1) | (cz & 1);
        valid[s] = true;
        qx[s] = cx;
        qy[s] = cy;
        qz[s] = cz;
        value[s] = v;
    }
}

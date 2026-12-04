package dev.corelix.core;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Упрощённое хранилище поверхности мира: на каждый чанк сетка 4x4 (ячейка 4x4 блока) с высотой и цветом.
 * Пишут сюда клиент (загруженные чанки) и сэмплер интегрированного сервера, читает рендер.
 */
public final class LodStore {
    /** Ячеек по стороне чанка. */
    /** Клеток на сторону чанка: 4 (клетка 4x4 блока) или 8 (2x2 блока). Задаётся один раз при старте, до создания данных. */
    public static volatile int GRID = 4;

    public static void setGrid(String detail) {
        GRID = "high".equalsIgnoreCase(detail == null ? "" : detail.trim()) ? 8 : 4;
    }

    /** Размер клетки в блоках. */
    public static int cell() {
        return 16 / GRID;
    }

    public static final class Cell {
        /** Высота верха поверхности (y первого свободного блока над ней). */
        public final short[] height = new short[GRID * GRID];
        /** Цвет 0xRRGGBB. */
        public final int[] rgb = new int[GRID * GRID];
    }

    private static final ConcurrentHashMap<String, LodStore> STORES = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, Cell> cells = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, AtomicInteger> versions = new ConcurrentHashMap<>();

    /** Хранилище измерения (например "minecraft:overworld"). */
    public static LodStore of(String dimension) {
        return STORES.computeIfAbsent(dimension, k -> new LodStore());
    }

    public static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    public static int keyX(long key) {
        return (int) (key >> 32);
    }

    public static int keyZ(long key) {
        return (int) key;
    }

    /** Ключ региона 8x8 чанков, в котором лежит чанк. */
    public static long regionOf(int chunkX, int chunkZ) {
        return key(chunkX >> 3, chunkZ >> 3);
    }

    public void put(int chunkX, int chunkZ, Cell cell) {
        cells.put(key(chunkX, chunkZ), cell);
        versions.computeIfAbsent(regionOf(chunkX, chunkZ), k -> new AtomicInteger()).incrementAndGet();
    }

    public Cell get(int chunkX, int chunkZ) {
        return cells.get(key(chunkX, chunkZ));
    }

    public boolean has(int chunkX, int chunkZ) {
        return cells.containsKey(key(chunkX, chunkZ));
    }

    /** Версия региона: растёт при каждом изменении, по ней рендер понимает, что сетку надо построить заново. */
    public int version(long regionKey) {
        AtomicInteger v = versions.get(regionKey);
        return v == null ? 0 : v.get();
    }

    public Collection<Long> regionKeys() {
        return versions.keySet();
    }

    public int size() {
        return cells.size();
    }

    public void clear() {
        cells.clear();
        versions.clear();
    }
}

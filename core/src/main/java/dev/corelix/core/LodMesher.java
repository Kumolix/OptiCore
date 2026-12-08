package dev.corelix.core;

/** Строит из {@link LodStore} четырёхугольники для региона 8x8 чанков. Не зависит от Minecraft. */
public final class LodMesher {
    /** Размер региона в чанках. */
    public static final int REGION = 8;
    /** Насколько ниже настоящей поверхности рисуется LOD, чтобы настоящие блоки перекрывали его без мерцания. */
    private static final float SINK = 1.0f;
    /** В полосе у границы настоящих чанков LOD опускается глубже: выбросы между точками выборки не торчат из рельефа на стыке. */
    private static final float SEAM_SINK = 6.0f;
    private static final int SEAM_WIDTH = 3;
    /** С этого расстояния (в чанках) клетки склеиваются по 2x2, с FAR2 до одной на чанк: дальний LOD не раздувает буферы. */
    private static final int NEAR = 12;
    private static final int FAR1 = 40;
    private static final int FAR2 = 72;
    /** Если сосед ещё не загружен, стенка идёт вниз на столько блоков, чтобы край не висел в воздухе тонкой лентой. */
    private static final float SKIRT = 24.0f;

    public interface QuadSink {
        void quad(float x0, float y0, float z0, float x1, float y1, float z1,
                float x2, float y2, float z2, float x3, float y3, float z3, int argb);
    }

    private LodMesher() {}

    /**
     * Координаты x и z отсчитываются от начала региона (rx*128, rz*128), y абсолютная.
     *
     * @param camX      чанк камеры
     * @param camZ      чанк камеры
     * @param exclude   чанки не дальше этого расстояния (по максимуму модулей) от камеры пропускаются, там настоящие чанки; меньше 0 значит ничего не пропускать
     * @return число построенных четырёхугольников
     */
    public static int build(LodStore store, int regionX, int regionZ, int camX, int camZ, int exclude, QuadSink out) {
        int quads = 0;
        int g = LodStore.GRID;
        int cb = LodStore.cell();
        for (int lz = 0; lz < REGION; lz++) {
            for (int lx = 0; lx < REGION; lx++) {
                int cx = regionX * REGION + lx;
                int cz = regionZ * REGION + lz;
                LodStore.Cell cell = store.get(cx, cz);
                if (cell == null) {
                    continue;
                }
                if (exclude >= 0 && Math.max(Math.abs(cx - camX), Math.abs(cz - camZ)) <= exclude) {
                    continue;
                }
                int d = Math.max(Math.abs(cx - camX), Math.abs(cz - camZ));
                int s = scale(d);
                float sk = sink(cx, cz, camX, camZ, exclude);
                for (int j = 0; j < g; j += s) {
                    for (int i = 0; i < g; i += s) {
                        int gx = cx * g + i;
                        int gz = cz * g + j;
                        float h = group(store, gx, gz, s, false) - sk;
                        int rgb = group(store, gx, gz, s, true);
                        float x0 = lx * 16 + i * cb;
                        float z0 = lz * 16 + j * 4;
                        float x1 = x0 + 4 * s;
                        float z1 = z0 + 4 * s;
                        out.quad(x0, h, z0, x0, h, z1, x1, h, z1, x1, h, z0, argb(rgb, 1.0f));
                        quads++;
                        // север (-z), юг (+z), запад (-x), восток (+x)
                        quads += wall(store, out, camX, camZ, exclude, s, gx, gz - s, h, x0, z0, x1, z0, true, rgb, 0.8f);
                        quads += wall(store, out, camX, camZ, exclude, s, gx, gz + s, h, x0, z1, x1, z1, false, rgb, 0.8f);
                        quads += wall(store, out, camX, camZ, exclude, s, gx - s, gz, h, x0, z0, x0, z1, false, rgb, 0.6f);
                        quads += wall(store, out, camX, camZ, exclude, s, gx + s, gz, h, x1, z0, x1, z1, true, rgb, 0.6f);
                    }
                }
            }
        }
        return quads;
    }

    /** Вертикальная стенка вдоль ребра (ax,az)-(bx,bz) до высоты соседа (или вниз на SKIRT, если соседа нет). */
    private static int wall(LodStore store, QuadSink out, int camX, int camZ, int exclude, int s, int ngx, int ngz, float h,
            float ax, float az, float bx, float bz, boolean flip, int rgb, float shade) {
        Integer n = n(store, ngx, ngz, s);
        float low = n == null ? h - SKIRT
                : n - sink(Math.floorDiv(ngx, LodStore.GRID), Math.floorDiv(ngz, LodStore.GRID), camX, camZ, exclude);
        if (low >= h) {
            return 0;
        }
        int c = argb(rgb, shade);
        if (flip) {
            out.quad(ax, low, az, ax, h, az, bx, h, bz, bx, low, bz, c);
        } else {
            out.quad(ax, low, az, bx, low, bz, bx, h, bz, ax, h, az, c);
        }
        return 1;
    }

    /** Во сколько клеток по стороне склеивается группа на этом расстоянии: целевой размер клетки 2/4 блока у камеры, 8 с FAR1, 16 с FAR2. */
    static int scale(int d) {
        int c = LodStore.cell();
        int target = d >= FAR2 ? 16 : d >= FAR1 ? 8 : d >= NEAR ? Math.max(c, 4) : c;
        return Math.max(1, target / c);
    }

    private static float sink(int cx, int cz, int camX, int camZ, int exclude) {
        if (exclude >= 0 && Math.max(Math.abs(cx - camX), Math.abs(cz - camZ)) <= exclude + SEAM_WIDTH) {
            return SEAM_SINK;
        }
        return SINK;
    }

    private static Integer n(LodStore store, int gx, int gz, int s) {
        LodStore.Cell c = store.get(Math.floorDiv(gx, LodStore.GRID), Math.floorDiv(gz, LodStore.GRID));
        return c == null ? null : group(store, gx, gz, s, false);
    }

    /** Среднее (высота или цвет) по группе s x s клеток, в которую попадает клетка (gx, gz); все клетки группы лежат в одном чанке. */
    private static int group(LodStore store, int gx, int gz, int s, boolean color) {
        int g = LodStore.GRID;
        LodStore.Cell c = store.get(Math.floorDiv(gx, g), Math.floorDiv(gz, g));
        int ox = Math.floorMod(gx, g) / s * s;
        int oz = Math.floorMod(gz, g) / s * s;
        if (s == 1) {
            int k = oz * g + ox;
            return color ? c.rgb[k] : c.height[k];
        }
        long sum = 0;
        long r = 0, gr = 0, b = 0;
        for (int j = 0; j < s; j++) {
            for (int i = 0; i < s; i++) {
                int k = (oz + j) * g + ox + i;
                sum += c.height[k];
                int rgb = c.rgb[k];
                r += (rgb >> 16) & 0xFF;
                gr += (rgb >> 8) & 0xFF;
                b += rgb & 0xFF;
            }
        }
        int n = s * s;
        if (!color) {
            return (int) Math.round(sum / (double) n);
        }
        return ((int) (r / n) << 16) | ((int) (gr / n) << 8) | (int) (b / n);
    }

    static int argb(int rgb, float shade) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * shade));
        int gr = Math.min(255, (int) (((rgb >> 8) & 0xFF) * shade));
        int b = Math.min(255, (int) ((rgb & 0xFF) * shade));
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }
}

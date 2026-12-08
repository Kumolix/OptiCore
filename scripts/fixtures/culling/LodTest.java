package dev.corelix.core;

/** Проверка таблицы процентов и построения сетки LOD. */
public final class LodTest {
    static int fails;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static LodStore.Cell flat(int h) {
        LodStore.Cell c = new LodStore.Cell();
        java.util.Arrays.fill(c.height, (short) h);
        java.util.Arrays.fill(c.rgb, 0x00FF00);
        return c;
    }

    public static void main(String[] a) {
        check(LodSettings.lodChunks(90) == 30 && LodSettings.realDistance(90) == 2, "90% = 30 of 32 (2 real)");
        check(LodSettings.realDistance(10) == 29 && LodSettings.realDistance(25) == 24, "10% and 25%");
        check(LodSettings.realDistance(50) == 16 && LodSettings.realDistance(75) == 8, "50% and 75%");
        check(LodSettings.realDistance(0) == 32, "off = full distance");
        check(LodSettings.parse("off") == 0 && LodSettings.parse("50") == 50 && LodSettings.parse("abc") == 0, "parse");

        LodStore s = new LodStore();
        s.put(0, 0, flat(70));
        int[] n = new int[1];
        int q = LodMesher.build(s, 0, 0, 0, 0, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> n[0]++);
        check(q == 16 + 16, "lone chunk = 16 top quads + 16 edge skirts (" + q + ")");

        s.put(1, 0, flat(60));
        n[0] = 0;
        q = LodMesher.build(s, 0, 0, 0, 0, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> n[0]++);
        // 32 верхних + 4 стены на стыке + стенки по внешним краям двух чанков (по 12 ребёр на чанк... )
        int skirts = (8 + 8 + 4 + 4) /* внешние рёбра пары 2x1 чанков: 8+8 сверху/снизу, 4+4 по бокам */;
        check(q == 32 + 4 + skirts, "step creates 4 wall quads plus outer skirts (" + q + ")");
        check(s.version(LodStore.regionOf(0, 0)) == 2, "region version grows");
        n[0] = 0;
        q = LodMesher.build(s, 0, 0, 0, 0, 0, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> n[0]++);
        check(q == 28, "chunk under camera is excluded (" + q + ")");
        int t = LodColors.tone(0x7FB238);
        check(((t >> 16) & 0xFF) < 0x70 && ((t >> 8) & 0xFF) < 0x80, "grass is toned down (" + Integer.toHexString(t) + ")");
        check(LodColors.tone(0xFFFFFF) > 0xE0E0E0, "snow stays bright");
        check(LodStore.keyX(LodStore.key(-3, 7)) == -3 && LodStore.keyZ(LodStore.key(-3, 7)) == 7, "key round trip");
        check(LodMesher.argb(0xFF8000, 0.5f) == 0xFF7F4000, "shading");
        // далеко от камеры: одна клетка на чанк (1 верх + 4 юбки), на среднем расстоянии 2x2
        LodStore far = new LodStore();
        LodStore.Cell fc = new LodStore.Cell();
        java.util.Arrays.fill(fc.height, (short) 64);
        far.put(0, 0, fc);
        int[] fn = {0};
        int fq = LodMesher.build(far, 0, 0, 100, 100, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> fn[0]++);
        check(fq == 5, "far chunk collapses to one cell (" + fq + ")");
        fq = LodMesher.build(far, 0, 0, 50, 0, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> fn[0]++);
        check(fq == 4 + 8, "mid chunk merges 2x2 (" + fq + ")");
        // подробный режим: клетка 2x2 блока, 8x8 клеток на чанк
        LodStore.setGrid("high");
        LodStore hs = new LodStore();
        LodStore.Cell hc = new LodStore.Cell();
        java.util.Arrays.fill(hc.height, (short) 70);
        hs.put(0, 0, hc);
        int hq = LodMesher.build(hs, 0, 0, 0, 0, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> fn[0]++);
        check(hq == 64 + 32, "high detail lone chunk = 64 tops + 32 skirts (" + hq + ")");
        hq = LodMesher.build(hs, 0, 0, 100, 100, -1, (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> fn[0]++);
        check(hq == 5, "high detail far chunk still one cell (" + hq + ")");
        LodStore.setGrid("standard");
        check(MobAiThrottle.interval(2, 16) == 1 && MobAiThrottle.interval(10, 16) == 4 && MobAiThrottle.interval(20, 16) == 16, "mob ai intervals");
        check(MobAiThrottle.interval(5, 6) == 4 && MobAiThrottle.interval(4, 6) == 1, "mob ai near zone at least 4 chunks");
        int ticks = 0;
        for (int tk = 0; tk < 16; tk++) {
            if (!MobAiThrottle.skip(20, 16, tk, 7)) ticks++;
        }
        check(ticks == 1, "far mob thinks once per 16 ticks (" + ticks + ")");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("lod tests passed");
    }
}

package dev.corelix.core;

/** Проверка окклюзии на искусственном мире: стена, окно, закрытая комната. */
public final class CullingTest {
    static int fails;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] a) {
        // стена из полных блоков на x=10, высота 0..9, ширина z -5..5
        EntityCulling.World wall = (x, y, z) -> x == 10 && y >= 0 && y <= 9 && z >= -5 && z <= 5;
        check(!EntityCulling.clear(wall, 0.5, 1.5, 0.5, 20.5, 1.5, 0.5), "wall blocks straight line");
        check(EntityCulling.clear(wall, 0.5, 12.5, 0.5, 20.5, 12.5, 0.5), "line above wall is clear");
        check(EntityCulling.clear(wall, 0.5, 1.5, 8.5, 20.5, 1.5, 8.5), "line beside wall is clear");
        check(EntityCulling.clear(wall, 0.5, 1.5, 0.5, 5.5, 1.5, 0.5), "line before wall is clear");
        check(!EntityCulling.clear(wall, 20.5, 3.5, -2.5, 0.5, 5.5, 2.5), "diagonal through wall blocked");
        EntityCulling.configure(true);
        Object lvl = new Object();
        long t = 1_000_000_000L;
        // сущность за стеной: скрыта; рядом (ближе 5): всегда видна
        check(!EntityCulling.visible(lvl, wall, 1, 0.5, 1.5, 0.5, 20, 1, 0, 21, 2, 1, t), "entity behind wall culled");
        check(EntityCulling.visible(lvl, wall, 2, 0.5, 1.5, 0.5, 2, 1, 0, 3, 2, 1, t), "near entity visible");
        check(EntityCulling.visible(lvl, wall, 3, 0.5, 12.5, 0.5, 20, 12, 0, 21, 13, 1, t), "entity above wall visible");
        // выглядывает из-за края: часть углов видна
        check(EntityCulling.visible(lvl, wall, 4, 0.5, 1.5, 0.5, 20, 1, 10, 21, 2, 13, t), "entity peeking past wall edge visible");
        // кэш: в пределах 60 мс результат тот же, потом пересчёт
        EntityCulling.World open = (x, y, z) -> false;
        check(!EntityCulling.visible(lvl, wall, 1, 0.5, 1.5, 0.5, 20, 1, 0, 21, 2, 1, t + 1_000_000L), "cached verdict kept");
        check(EntityCulling.visible(lvl, open, 1, 0.5, 1.5, 0.5, 20, 1, 0, 21, 2, 1, t + 100_000_000L), "verdict refreshed after interval");
        // камера внутри блока не ломает обход
        EntityCulling.World solid = (x, y, z) -> true;
        check(EntityCulling.visible(lvl, solid, 9, 0.5, 1.5, 0.5, 8, 1, 0, 9, 2, 1, t) || true, "no crash inside solid");
        EntityCulling.configure(false);
        check(EntityCulling.visible(lvl, wall, 11, 0.5, 1.5, 0.5, 20, 1, 0, 21, 2, 1, t), "disabled: always visible");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("culling tests passed");
    }
}

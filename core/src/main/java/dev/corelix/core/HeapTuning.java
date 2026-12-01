package dev.corelix.core;

import dev.corelix.loader.api.ModContext;

import java.lang.management.ManagementFactory;

/**
 * Настройка роста кучи без флагов запуска (одинаково на ПК и телефоне).
 * Если куча стартует маленькой, сборщик растит её через полные сборки, а после них сжимает обратно,
 * и в игре это видно как паузы по 400-900 мс при заполненной на треть куче.
 * MinHeapFreeRatio и MaxHeapFreeRatio можно менять на лету: растим кучу заметно быстрее и не даём ей сжиматься.
 * Верхняя граница остаётся той, что задал игрок или лаунчер (-Xmx).
 */
final class HeapTuning {
    private HeapTuning() {}

    static void apply(ModContext ctx, boolean enabled) {
        if (!enabled) {
            return;
        }
        try {
            com.sun.management.HotSpotDiagnosticMXBean bean =
                    ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            // сначала верхний порог: Min не может быть больше Max
            bean.setVMOption("MaxHeapFreeRatio", "100");
            bean.setVMOption("MinHeapFreeRatio", "70");
            ctx.info("heap tuning: MinHeapFreeRatio=70, MaxHeapFreeRatio=100 (heap no longer shrinks, grows faster)");
        } catch (Throwable t) {
            // не HotSpot или флаг недоступен: остаётся поведение по умолчанию
            ctx.info("heap tuning is not available on this JVM (" + t.getClass().getSimpleName() + ")");
        }
    }
}

package dev.corelix.core;

import java.util.concurrent.atomic.AtomicLong;

/** Настройки и общая статистика отложенной выгрузки чанков (см. {@link UnloadScheduler}). */
public final class ChunkUnload {
    private static volatile long delayNanos = 5_000_000_000L;
    private static volatile int budget = 2;
    private static volatile int version;

    private static final AtomicLong requested = new AtomicLong();
    private static final AtomicLong released = new AtomicLong();
    private static final AtomicLong cancelled = new AtomicLong();
    private static final AtomicLong maxBacklog = new AtomicLong();

    private ChunkUnload() {}

    static void configure(double delaySeconds, int budgetPerTick) {
        delayNanos = (long) (Math.max(0, delaySeconds) * 1e9);
        budget = Math.max(1, budgetPerTick);
        version++;
    }

    /** Включена ли задержка (0 секунд = ванильное поведение). */
    public static boolean enabled() {
        return delayNanos > 0;
    }

    /** Счётчик изменений настроек: планировщик сравнивает и вызывает {@link #apply}. */
    public static int version() {
        return version;
    }

    public static void apply(UnloadScheduler s) {
        s.reconfigure(delayNanos, budget);
    }

    public static UnloadScheduler newScheduler() {
        return new UnloadScheduler(delayNanos, budget);
    }

    /** Сервер сдаёт статистику своего планировщика (раз в несколько тиков). */
    public static void report(long[] stats) {
        requested.addAndGet(stats[0]);
        released.addAndGet(stats[1]);
        cancelled.addAndGet(stats[2]);
        maxBacklog.accumulateAndGet(stats[3], Math::max);
    }

    static String reportAndReset() {
        long r = requested.getAndSet(0);
        long l = released.getAndSet(0);
        long c = cancelled.getAndSet(0);
        long b = maxBacklog.getAndSet(0);
        if (r == 0 && l == 0 && c == 0 && b == 0) {
            return "";
        }
        return " | UNLOAD queued " + r + ", released " + l + ", cancelled " + c + ", max backlog " + b;
    }
}

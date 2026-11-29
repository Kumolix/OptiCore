package dev.corelix.core;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;

/**
 * Отложенная выгрузка чанков: чанк, ставший ненужным, выгружается не сразу, а через {@code delay}, и не пачкой, а
 * по несколько штук за тик. Чистая логика без классов Minecraft (ключ это упакованная позиция чанка).
 *
 * <p>Порядок обхода равен порядку постановки: время выгрузки растёт монотонно, поэтому первыми готовы самые старые.
 * Повторная постановка того же ключа сбрасывает таймер (чанк успели снова запросить и снова забыть).
 * Не потокобезопасен: вызывается только с потока сервера.
 */
public final class UnloadScheduler {
    private final LinkedHashMap<Long, Long> due = new LinkedHashMap<>();
    private long delayNanos;
    private int baseBudget;

    // статистика за период (читает профайлер, поэтому volatile-счётчики не нужны: нужен лишь порядок величин)
    private long requested, released, cancelled, maxBacklog;

    public UnloadScheduler(long delayNanos, int baseBudget) {
        this.delayNanos = delayNanos;
        this.baseBudget = Math.max(1, baseBudget);
    }

    /** Игра хочет выгрузить чанк: ставим в очередь с таймером. */
    public void request(long key, long nowNanos) {
        due.remove(key);
        due.put(key, nowNanos + delayNanos);
        requested++;
        maxBacklog = Math.max(maxBacklog, due.size());
    }

    /**
     * Выдаёт чанки, которым пора на выгрузку. За вызов не больше {@code baseBudget + backlog/32} штук (очередь не копится).
     * {@code stillUnneeded}: чанк всё ещё не нужен (иначе его снова запросили, и выгружать нельзя).
     * При {@code all} отдаёт всё сразу, без таймеров и лимита (сохранение мира, остановка сервера).
     */
    public void release(long nowNanos, boolean all, LongPredicate stillUnneeded, LongConsumer out) {
        int budget = all ? Integer.MAX_VALUE : baseBudget + due.size() / 32;
        Iterator<Map.Entry<Long, Long>> it = due.entrySet().iterator();
        while (it.hasNext() && budget > 0) {
            Map.Entry<Long, Long> e = it.next();
            if (!all && e.getValue() - nowNanos > 0) {
                break; // дальше только более поздние
            }
            long key = e.getKey();
            it.remove();
            if (stillUnneeded.test(key)) {
                out.accept(key);
                released++;
                budget--;
            } else {
                cancelled++;
            }
        }
    }

    /** Применяет новые настройки к уже работающему планировщику (ждущие чанки сохраняют свои сроки). */
    public void reconfigure(long delayNanos, int baseBudget) {
        this.delayNanos = delayNanos;
        this.baseBudget = Math.max(1, baseBudget);
    }

    public int backlog() {
        return due.size();
    }

    /** Статистика за период и сброс: {requested, released, cancelled, maxBacklog}. */
    public long[] drainStats() {
        long[] s = {requested, released, cancelled, maxBacklog};
        requested = released = cancelled = 0;
        maxBacklog = due.size();
        return s;
    }
}

package dev.corelix.api;

import java.util.List;

/** Список загруженных модов (для экрана «Моды» и диагностики). Заполняется загрузчиком до запуска игры. */
public final class Mods {
    /** Сведения об одном моде. */
    public record Info(String id, String name, String version) {}

    private static volatile List<Info> loaded = List.of();

    private Mods() {}

    public static List<Info> loaded() {
        return loaded;
    }

    /** Вызывается только загрузчиком. */
    public static void set(List<Info> mods) {
        loaded = List.copyOf(mods);
    }
}

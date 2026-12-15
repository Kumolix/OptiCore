package dev.corelix.api;

import java.util.List;

/** Список загруженных модов (для экрана «Моды» и диагностики). Заполняется загрузчиком до запуска игры. */
public final class Mods {
    /** Сведения об одном моде. */
    public static final class Info {
        private final String id;
        private final String name;
        private final String version;

        public Info(String id, String name, String version) {
            this.id = id;
            this.name = name;
            this.version = version;
        }

        public String id() { return id; }
        public String name() { return name; }
        public String version() { return version; }
    }

    private static volatile List<Info> loaded = java.util.Collections.emptyList();

    private Mods() {}

    private static final java.util.List<Info> external = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Моды, которые подключил другой слой совместимости (например FabriCore с Fabric-модами). Показываются после модов Corelix. */
    public static void addExternal(Info info) {
        external.add(info);
    }

    public static List<Info> loaded() {
        if (external.isEmpty()) {
            return loaded;
        }
        java.util.List<Info> all = new java.util.ArrayList<>(loaded);
        all.addAll(external);
        return all;
    }

    /** Вызывается только загрузчиком. */
    public static void set(List<Info> mods) {
        loaded = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(mods));
    }
}

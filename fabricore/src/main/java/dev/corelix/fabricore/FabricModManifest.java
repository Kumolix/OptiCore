package dev.corelix.fabricore;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Разобранный fabric.mod.json (схема версии 1). Поля, которые Corelix не использует, пропускаются. */
public record FabricModManifest(
        String id,
        String version,
        String name,
        String environment,
        Map<String, List<String>> entrypoints,
        Map<String, String> depends,
        Map<String, String> breaks,
        List<MixinConfig> mixins,
        String accessWidener,
        List<String> provides,
        List<String> nestedJars,
        Path path,
        String icon) {

    /** Конфиг Mixin и среда, для которой он нужен ("*", "client" или "server"). */
    public record MixinConfig(String config, String environment) {}

    public static final String FILE_NAME = "fabric.mod.json";

    @SuppressWarnings("unchecked")
    public static FabricModManifest parse(String json, Path jar) {
        Object root = MiniJson.parse(json);
        if (!(root instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("fabric.mod.json must be an object");
        }
        Map<String, Object> m = (Map<String, Object>) root;
        String id = str(m, "id");
        if (id == null) {
            throw new IllegalArgumentException("missing field: id");
        }
        String version = str(m, "version");
        String name = str(m, "name");
        String env = str(m, "environment");

        Map<String, List<String>> entrypoints = new LinkedHashMap<>();
        if (m.get("entrypoints") instanceof Map<?, ?> eps) {
            for (Map.Entry<?, ?> e : eps.entrySet()) {
                List<String> classes = new ArrayList<>();
                if (e.getValue() instanceof List<?> list) {
                    for (Object o : list) {
                        String v = entryValue(o);
                        if (v != null) {
                            classes.add(v);
                        }
                    }
                }
                entrypoints.put(String.valueOf(e.getKey()), List.copyOf(classes));
            }
        }

        List<MixinConfig> mixins = new ArrayList<>();
        if (m.get("mixins") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s) {
                    mixins.add(new MixinConfig(s, "*"));
                } else if (o instanceof Map<?, ?> om && om.get("config") instanceof String c) {
                    mixins.add(new MixinConfig(c, om.get("environment") instanceof String en ? en : "*"));
                }
            }
        }

        List<String> provides = new ArrayList<>();
        if (m.get("provides") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s) {
                    provides.add(s);
                }
            }
        }

        List<String> nested = new ArrayList<>();
        if (m.get("jars") instanceof List<?> jl) {
            for (Object o : jl) {
                if (o instanceof Map<?, ?> om && om.get("file") instanceof String f) {
                    nested.add(f);
                }
            }
        }

        return new FabricModManifest(
                id,
                version == null ? "0" : version,
                name == null ? id : name,
                env == null ? "*" : env,
                Map.copyOf(entrypoints),
                versions(m.get("depends")),
                versions(m.get("breaks")),
                List.copyOf(mixins),
                m.get("accessWidener") instanceof String aw ? aw : null,
                List.copyOf(provides),
                List.copyOf(nested),
                jar,
                icon(m.get("icon")));
    }

    /** Иконка: строка или объект {"размер": "путь"}; из объекта берётся самая большая. */
    private static String icon(Object o) {
        if (o instanceof String s) {
            return s;
        }
        if (o instanceof Map<?, ?> om) {
            String best = null;
            int bestSize = -1;
            for (Map.Entry<?, ?> e : om.entrySet()) {
                try {
                    int size = Integer.parseInt(String.valueOf(e.getKey()).trim());
                    if (e.getValue() instanceof String v && size > bestSize) {
                        best = v;
                        bestSize = size;
                    }
                } catch (NumberFormatException ignored) {
                    // пропускаем ключи не из чисел
                }
            }
            return best;
        }
        return null;
    }

    /** Точка входа это строка "pkg.Class" или "pkg.Class::method", либо объект {"value": "...", "adapter": "..."}. */
    private static String entryValue(Object o) {
        if (o instanceof String s) {
            return s;
        }
        if (o instanceof Map<?, ?> om && om.get("value") instanceof String v) {
            return v;
        }
        return null;
    }

    /** Зависимости: id -> ограничение версии; значением бывает строка или массив строк (берём как "a || b"). */
    private static Map<String, String> versions(Object o) {
        Map<String, String> out = new LinkedHashMap<>();
        if (o instanceof Map<?, ?> deps) {
            for (Map.Entry<?, ?> e : deps.entrySet()) {
                String v;
                if (e.getValue() instanceof String s) {
                    v = s;
                } else if (e.getValue() instanceof List<?> l) {
                    StringBuilder sb = new StringBuilder();
                    for (Object x : l) {
                        if (sb.length() > 0) {
                            sb.append(" || ");
                        }
                        sb.append(x);
                    }
                    v = sb.toString();
                } else {
                    v = "*";
                }
                out.put(String.valueOf(e.getKey()), v);
            }
        }
        return Map.copyOf(out);
    }

    private static String str(Map<String, Object> m, String key) {
        return m.get(key) instanceof String s && !s.isBlank() ? s : null;
    }

    /** Нужен ли мод в клиенте. */
    public boolean runsOnClient() {
        return !environment.equals("server");
    }
}

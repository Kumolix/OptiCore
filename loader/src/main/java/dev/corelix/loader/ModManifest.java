package dev.corelix.loader;

import dev.corelix.api.Corelix;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Манифест мода: файл {@code corelix.mod.properties} в корне jar.
 * Только jar с таким файлом считаются модами Corelix, остальное из папки mods игнорируется.
 */
public final class ModManifest {
    private final String id;
    private final String version;
    private final String name;
    private final String entrypoint;
    private final List<String> depends;
    private final List<String> mixins;
    private final int api;
    private final Path path;
    private final String icon;

    ModManifest(String id, String version, String name, String entrypoint, List<String> depends,
            List<String> mixins, int api, Path path, String icon) {
        this.id = id;
        this.version = version;
        this.name = name;
        this.entrypoint = entrypoint;
        this.depends = depends;
        this.mixins = mixins;
        this.api = api;
        this.path = path;
        this.icon = icon;
    }

    public String id() { return id; }
    public String version() { return version; }
    public String name() { return name; }
    public String entrypoint() { return entrypoint; }
    public List<String> depends() { return depends; }
    public List<String> mixins() { return mixins; }
    public int api() { return api; }
    public Path path() { return path; }
    /** Путь к PNG-иконке внутри jar (ключ {@code icon}) или null. */
    public String icon() { return icon; }

    public static final String FILE_NAME = "corelix.mod.properties";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_-]{1,63}");

    /** @throws IllegalArgumentException с понятным текстом, если манифест некорректен */
    static ModManifest parse(Properties p, Path jar) {
        String id = trimmed(p, "id");
        if (id == null) {
            throw new IllegalArgumentException("missing field: id");
        }
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("invalid id '" + id + "' (expected [a-z][a-z0-9_-]{1,63})");
        }
        String entrypoint = trimmed(p, "entrypoint");
        if (entrypoint == null) {
            throw new IllegalArgumentException("missing field: entrypoint");
        }
        int api = 1;
        String apiRaw = trimmed(p, "api");
        if (apiRaw != null) {
            try {
                api = Integer.parseInt(apiRaw);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("api must be a number, not '" + apiRaw + "'");
            }
        }
        if (api > Corelix.API_VERSION) {
            throw new IllegalArgumentException(
                    "requires API " + api + ", loader supports " + Corelix.API_VERSION);
        }
        List<String> depends = new ArrayList<>();
        String dependsRaw = trimmed(p, "depends");
        if (dependsRaw != null) {
            for (String d : dependsRaw.split(",")) {
                d = d.trim();
                if (d.isEmpty()) {
                    continue;
                }
                if (!ID.matcher(d).matches()) {
                    throw new IllegalArgumentException("invalid id in depends: '" + d + "'");
                }
                depends.add(d);
            }
        }
        List<String> mixins = new ArrayList<>();
        String mixinsRaw = trimmed(p, "mixins");
        if (mixinsRaw != null) {
            for (String m : mixinsRaw.split(",")) {
                m = m.trim();
                if (!m.isEmpty()) {
                    mixins.add(m);
                }
            }
        }
        String version = trimmed(p, "version");
        String name = trimmed(p, "name");
        return new ModManifest(
                id,
                version == null ? "0" : version,
                name == null ? id : name,
                entrypoint,
                java.util.Collections.unmodifiableList(new java.util.ArrayList<>(depends)),
                java.util.Collections.unmodifiableList(new java.util.ArrayList<>(mixins)),
                api,
                jar,
                trimmed(p, "icon"));
    }

    private static String trimmed(Properties p, String key) {
        String v = p.getProperty(key);
        if (v == null) {
            return null;
        }
        v = v.trim();
        return v.isEmpty() ? null : v;
    }
}

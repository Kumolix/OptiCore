package dev.corelix.fabricore;

import dev.corelix.api.ModContext;
import dev.corelix.api.Mods;
import dev.corelix.remap.FabricModRemapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Подключение Fabric-модов: вложенные jar, проверка зависимостей, перевод Intermediary в имена клиента (с кэшем),
 * добавление в classpath и регистрация конфигов Mixin. Любая ошибка отдельного мода превращается в предупреждение:
 * игра запускается и без него.
 */
public final class FabricRuntime {
    /** Идентификаторы, которые даёт сама игра или загрузчик, их не нужно искать среди модов. */
    private static final Set<String> BUILTIN = Set.of("minecraft", "java", "fabricloader", "fabric-loader");

    private static final List<LoadedMod> MODS = new CopyOnWriteArrayList<>();
    private static volatile Path gameDir = Path.of(".");
    private static volatile ModContext context;
    private static final AccessWideners WIDENERS = new AccessWideners();
    private static volatile boolean widenersRegistered;
    /** Версия ремаппера: растёт при изменении результата, чтобы старые кэшированные jar не использовались. */
    private static final String REMAP_VERSION = "r2";

    private FabricRuntime() {}

    public static List<LoadedMod> mods() {
        return MODS;
    }

    private static volatile List<LoadedMod> virtual;

    /**
     * Моды Corelix в виде Fabric-модов (без точек входа и миксинов): их видят ModMenu и проверки
     * {@code isModLoaded}. Если мод с таким id уже подключён как Fabric-мод, он не дублируется.
     */
    public static List<LoadedMod> virtualMods() {
        List<LoadedMod> v = virtual;
        if (v == null) {
            v = new ArrayList<>();
            for (Mods.Info i : Mods.loaded()) {
                if (i.path() == null || findReal(i.id()) != null) {
                    continue;
                }
                v.add(new LoadedMod(new FabricModManifest(i.id(), i.version(), i.name(), "*", Map.of(), Map.of(), Map.of(),
                        List.of(), null, List.of(), List.of(), i.path(), i.iconPath()), i.path()));
            }
            virtual = v;
        }
        return v;
    }

    private static LoadedMod findReal(String id) {
        for (LoadedMod m : MODS) {
            if (m.manifest().id().equals(id) || m.manifest().provides().contains(id)) {
                return m;
            }
        }
        return null;
    }

    public static LoadedMod find(String id) {
        LoadedMod real = findReal(id);
        if (real != null) {
            return real;
        }
        for (LoadedMod m : virtualMods()) {
            if (m.manifest().id().equals(id)) {
                return m;
            }
        }
        return null;
    }

    public static Path gameDir() {
        return gameDir;
    }

    static void info(String m) {
        ModContext c = context;
        if (c != null) {
            c.info(m);
        }
    }

    static void warn(String m) {
        ModContext c = context;
        if (c != null) {
            c.warn(m);
        }
    }

    static void load(ModContext ctx, List<FabricModManifest> found) {
        context = ctx;
        gameDir = ctx.gameDir();
        if (found.isEmpty()) {
            return;
        }
        try {
            doLoad(ctx, found);
        } catch (IOException | RuntimeException | LinkageError e) {
            ctx.warn("Fabric mods are not loaded: " + e);
        }
    }

    private static void doLoad(ModContext ctx, List<FabricModManifest> found) throws IOException {
        String mappings = System.getProperty("corelix.mappings");
        Path tiny = locateIntermediary();
        if (mappings == null || mappings.isBlank() || tiny == null) {
            ctx.warn("Fabric mods found, but mappings are missing (" + (mappings == null ? "client mappings" : "intermediary")
                    + "), they will not be loaded");
            return;
        }
        Path clientTxt = Path.of(mappings).toAbsolutePath();
        if (!intermediaryMatches(tiny, clientTxt)) {
            ctx.warn("intermediary.tiny does not match this Minecraft version (a bundle for another version?), "
                    + "Fabric mods are not loaded. Use the Corelix bundle built for your Minecraft version");
            return;
        }
        Path cacheDir = Path.of(System.getProperty("corelix.cache", gameDir.resolve("corelix").resolve("cache").toString()))
                .toAbsolutePath().resolve("fabric");
        Files.createDirectories(cacheDir);
        String mapsSig = Files.size(tiny) + ":" + Files.getLastModifiedTime(tiny).toMillis() + ":"
                + Files.size(clientTxt) + ":" + Files.getLastModifiedTime(clientTxt).toMillis();

        // 1. развернуть вложенные jar (jar-in-jar, так устроен Fabric API) и убрать повторы по id
        Map<String, FabricModManifest> byId = new LinkedHashMap<>();
        for (FabricModManifest m : found) {
            expand(m, cacheDir, byId, 0);
        }

        // 2. убрать моды для сервера и без зависимостей
        List<FabricModManifest> candidates = new ArrayList<>();
        for (FabricModManifest m : byId.values()) {
            if (m.runsOnClient()) {
                candidates.add(m);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            Set<String> present = new HashSet<>(BUILTIN);
            for (FabricModManifest m : candidates) {
                present.add(m.id());
                present.addAll(m.provides());
            }
            for (FabricModManifest m : new ArrayList<>(candidates)) {
                for (String dep : m.depends().keySet()) {
                    if (!present.contains(dep)) {
                        ctx.warn("Fabric mod '" + m.id() + "' skipped: requires '" + dep + "', which is not installed");
                        candidates.remove(m);
                        changed = true;
                        break;
                    }
                }
            }
        }

        // 3. порядок по зависимостям
        List<FabricModManifest> ordered = new ArrayList<>();
        Set<String> done = new HashSet<>(BUILTIN);
        List<FabricModManifest> rest = new ArrayList<>(candidates);
        while (!rest.isEmpty()) {
            boolean progress = false;
            for (FabricModManifest m : new ArrayList<>(rest)) {
                boolean ready = true;
                for (String dep : m.depends().keySet()) {
                    boolean satisfied = done.contains(dep);
                    if (!satisfied) {
                        for (FabricModManifest o : ordered) {
                            if (o.provides().contains(dep)) {
                                satisfied = true;
                            }
                        }
                    }
                    if (!satisfied) {
                        ready = false;
                        break;
                    }
                }
                if (ready) {
                    ordered.add(m);
                    done.add(m.id());
                    rest.remove(m);
                    progress = true;
                }
            }
            if (!progress) { // цикл зависимостей: берём как есть
                ordered.addAll(rest);
                break;
            }
        }

        // 4. перевод имён и подключение
        FabricModRemapper remapper = null;
        for (FabricModManifest m : ordered) {
            try {
                Path out = cacheDir.resolve(key(m.path(), mapsSig) + ".jar");
                if (!Files.exists(out)) {
                    if (remapper == null) {
                        long t0 = System.nanoTime();
                        remapper = FabricModRemapper.create(tiny, clientTxt);
                        ctx.info("Intermediary mappings ready in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
                    }
                    Path tmp = cacheDir.resolve(out.getFileName() + ".tmp");
                    java.util.Set<String> configs = new HashSet<>();
                    for (FabricModManifest.MixinConfig mc : m.mixins()) {
                        configs.add(mc.config());
                    }
                    remapper.remapJar(m.path(), tmp, configs);
                    Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                }
                ctx.addToClasspath(out);
                for (FabricModManifest.MixinConfig mc : m.mixins()) {
                    if (!mc.environment().equals("server")) {
                        ctx.registerMixinConfig(mc.config());
                    }
                }
                loadAccessWidener(ctx, m, out);
                MODS.add(new LoadedMod(m, out));
                Mods.addExternal(new Mods.Info(m.id(), m.name() + " (Fabric)", m.version()));
                ctx.info("Fabric mod " + m.id() + " " + m.version() + " connected");
            } catch (IOException | RuntimeException | LinkageError e) {
                ctx.warn("Fabric mod '" + m.id() + "' skipped: " + e);
            }
        }
    }

    /** Читает access widener мода из переведённого jar и включает преобразование классов игры. */
    private static void loadAccessWidener(ModContext ctx, FabricModManifest m, Path jar) {
        if (m.accessWidener() == null) {
            return;
        }
        try (JarFile jf = new JarFile(jar.toFile())) {
            JarEntry e = jf.getJarEntry(m.accessWidener());
            if (e == null) {
                ctx.warn("Fabric mod '" + m.id() + "': access widener " + m.accessWidener() + " not found");
                return;
            }
            String text = new String(jf.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
            int n = WIDENERS.load(text);
            ctx.info("Fabric mod " + m.id() + ": " + n + " access widener rules");
            if (!widenersRegistered && n > 0) {
                widenersRegistered = true;
                ctx.registerTransformer(WIDENERS);
            }
        } catch (IOException | RuntimeException e) {
            ctx.warn("Fabric mod '" + m.id() + "': access widener not applied: " + e);
        }
    }

    /** Добавляет мод и рекурсивно его вложенные jar. Первый найденный id побеждает. */
    private static void expand(FabricModManifest m, Path cacheDir, Map<String, FabricModManifest> byId, int depth) {
        if (byId.putIfAbsent(m.id(), m) != null) {
            warn("duplicate Fabric mod id '" + m.id() + "' skipped (" + m.path().getFileName() + ")");
            return;
        }
        if (depth > 3 || m.nestedJars().isEmpty()) {
            return;
        }
        try (JarFile jf = new JarFile(m.path().toFile())) {
            for (String nested : m.nestedJars()) {
                JarEntry e = jf.getJarEntry(nested);
                if (e == null) {
                    continue;
                }
                Path target = cacheDir.resolve("nested-" + sha1(m.path().getFileName() + "!" + nested) + ".jar");
                if (!Files.exists(target)) {
                    try (InputStream in = jf.getInputStream(e)) {
                        Path tmp = cacheDir.resolve(target.getFileName() + ".tmp");
                        Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                try (JarFile nj = new JarFile(target.toFile())) {
                    JarEntry nm = nj.getJarEntry(FabricModManifest.FILE_NAME);
                    if (nm == null) {
                        continue;
                    }
                    String json = new String(nj.getInputStream(nm).readAllBytes(), StandardCharsets.UTF_8);
                    expand(FabricModManifest.parse(json.startsWith("﻿") ? json.substring(1) : json, target),
                            cacheDir, byId, depth + 1);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            warn(m.id() + ": cannot read nested jars: " + e);
        }
    }

    /** intermediary лежит в бандле рядом с папкой mods: mods/corelix-fabricore.jar -> ../mappings/intermediary.tiny. */
    private static Path locateIntermediary() {
        try {
            Path self = Path.of(FabricRuntime.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path candidate = self.toAbsolutePath().getParent().getParent().resolve("mappings").resolve("intermediary.tiny");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        } catch (Exception ignored) {
            // нет доступа к расположению jar
        }
        String prop = System.getProperty("corelix.intermediary");
        if (prop != null && Files.isRegularFile(Path.of(prop))) {
            return Path.of(prop).toAbsolutePath();
        }
        return downloadIntermediary();
    }

    /** Бандл больше не возит intermediary: FabriCore сам скачивает его для текущей версии игры (один раз, кешируется). */
    private static Path downloadIntermediary() {
        String mc = System.getProperty("corelix.mc");
        if (mc == null || !mc.matches("[0-9][0-9A-Za-z._-]{0,15}")) {
            warn("Minecraft version unknown (corelix.mc), cannot fetch intermediary mappings");
            return null;
        }
        try {
            Path cache = Path.of(System.getProperty("corelix.cache", gameDir.resolve("corelix").resolve("cache").toString()))
                    .toAbsolutePath().resolve("intermediary");
            Files.createDirectories(cache);
            Path out = cache.resolve("intermediary-" + mc + ".tiny");
            if (Files.isRegularFile(out) && Files.size(out) > 0) {
                return out;
            }
            String url = "https://maven.fabricmc.net/net/fabricmc/intermediary/" + mc + "/intermediary-" + mc + "-v2.jar";
            info("downloading intermediary mappings for " + mc);
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "Corelix-FabriCore");
            if (c.getResponseCode() != 200) {
                warn("intermediary for " + mc + " not available: HTTP " + c.getResponseCode());
                return null;
            }
            Path tmp = cache.resolve("intermediary-" + mc + ".tiny.part");
            try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(c.getInputStream())) {
                for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    if (e.getName().equals("mappings/mappings.tiny")) {
                        Files.copy(z, tmp, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
                        return out;
                    }
                }
            } finally {
                c.disconnect();
            }
            warn("no mappings.tiny in intermediary jar for " + mc);
        } catch (IOException | RuntimeException e) {
            warn("cannot fetch intermediary mappings: " + e);
        }
        return null;
    }

    /**
     * Intermediary и client.txt должны быть от одной версии игры: обфусцированное имя Minecraft в tiny обязано
     * превращаться в net.minecraft.client.Minecraft. Иначе ремап тихо даёт мусор (NoSuchMethodError на чужих классах).
     */
    static boolean intermediaryMatches(Path tiny, Path clientTxt) {
        try {
            String obf = null;
            try (java.io.BufferedReader r = Files.newBufferedReader(tiny, StandardCharsets.UTF_8)) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.startsWith("c\t") && line.endsWith("\tnet/minecraft/class_310")) {
                        obf = line.split("\t")[1];
                        break;
                    }
                }
            }
            if (obf == null) {
                return false;
            }
            String want = "net.minecraft.client.Minecraft -> " + obf + ":";
            try (java.io.BufferedReader r = Files.newBufferedReader(clientTxt, StandardCharsets.UTF_8)) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.equals(want)) {
                        return true;
                    }
                }
            }
            return false;
        } catch (IOException e) {
            return true; // не смогли проверить: не мешаем загрузке
        }
    }

    private static String key(Path jar, String mapsSig) throws IOException {
        return sha1(REMAP_VERSION + "|" + jar.getFileName() + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis() + "|" + mapsSig);
    }

    private static String sha1(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.substring(0, 20);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

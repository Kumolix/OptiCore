package dev.corelix.loader;

import dev.corelix.api.Corelix;
import dev.corelix.api.CorelixMod;
import dev.corelix.api.Platform;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Точка входа. В профиле версии (json) {@code mainClass} заменяется на этот класс.
 * Порядок: найти библиотеки Corelix (libs), при наличии маппингов перегнать клиент в имена Mojang,
 * найти моды, построить {@link CorelixClassLoader}, вызвать точки входа модов
 * и только потом запустить ванильный {@code net.minecraft.client.main.Main}.
 *
 * <p>Свойства: {@code corelix.libs} (папка jar-библиотек, по умолчанию {@code <gameDir>/corelix/libs}),
 * {@code corelix.mappings} (файл client.txt Mojang, включает ремап), {@code corelix.cache}
 * (кэш ремапа, по умолчанию {@code <gameDir>/corelix/cache}), {@code corelix.mods} (папка модов, по умолчанию
 * {@code <gameDir>/mods}), {@code corelix.platform}, {@code corelix.mainClass}.
 */
public final class CorelixMain {
    /** Конфиги Mixin, которые моды добавили сами во время onInit (помимо ключа mixins в манифесте). */
    static final List<String> EXTRA_MIXIN_CONFIGS = new ArrayList<>();

    private static final String DEFAULT_MAIN = "net.minecraft.client.main.Main";

    private CorelixMain() {}

    public static void main(String[] args) throws Throwable {
        Path gameDir = parseGameDir(args);
        Log.info("loader " + Corelix.version() + ", platform " + Platform.current() + ", game dir " + gameDir);

        CorelixClassLoader loader;
        List<ModManifest> mods;
        try {
            List<Path> classpath = classpathPaths();
            List<Path> libs = discoverLibs(gameDir);
            String detectedMc = McVersion.detect(classpath); // до ремапа: у ремапнутого jar version.json может не быть
            if (detectedMc != null) {
                System.setProperty("corelix.mc", detectedMc);
                Log.info("Minecraft " + detectedMc);
            }

            String mappings = System.getProperty("corelix.mappings");
            if (mappings != null && !dev.corelix.api.Io.blank(mappings)) {
                Path clientJar = RemapStep.findClientJar(classpath);
                Path cache = java.nio.file.Paths.get(System.getProperty("corelix.cache",
                        gameDir.resolve("corelix").resolve("cache").toString())).toAbsolutePath().normalize();
                Path remapped = RemapStep.run(toUrls(libs), clientJar, java.nio.file.Paths.get(mappings).toAbsolutePath(), cache);
                classpath.set(classpath.indexOf(clientJar), remapped);
                Log.info("client: " + remapped.getFileName());
            }

            // Библиотеки Corelix (ASM, Mixin) идут первыми: загрузчик ищет классы по порядку, и наша версия ASM
            // должна побеждать любую старую копию, которая случайно лежит среди библиотек игры.
            List<Path> all = new ArrayList<>(libs);
            all.addAll(classpath);
            loader = new CorelixClassLoader(toUrls(all), CorelixMain.class.getClassLoader());
            Thread.currentThread().setContextClassLoader(loader);

            mods = DependencySorter.sort(discoverMods(gameDir, classpath));
            for (ModManifest mod : mods) {
                loader.addPath(mod.path());
            }
            for (ModManifest mod : mods) {
                initMod(mod, gameDir, loader);
            }
            initMixin(loader, mods);
            dev.corelix.api.Mods.set(mods.stream()
                    .map(m -> new dev.corelix.api.Mods.Info(m.id(), m.name(), m.version(), readIcon(m), m.path(), m.icon())).collect(java.util.stream.Collectors.toList()));
        } catch (ModLoadException e) {
            Log.error(e.getMessage(), null);
            System.exit(1);
            return;
        }
        Log.info("mods loaded: " + mods.size() + ", launching game");

        String mainName = System.getProperty("corelix.mainClass", DEFAULT_MAIN);
        Class<?> gameMain = Class.forName(mainName, true, loader);
        Method main = gameMain.getMethod("main", String[].class);
        try {
            main.invoke(null, (Object) args);
        } catch (InvocationTargetException e) {
            throw e.getCause() != null ? e.getCause() : e;
        }
    }

    /**
     * Папки с модами: corelix.mods (можно несколько через разделитель пути; по умолчанию gameDir/mods) и, если рядом
     * с первой есть папка clients (универсальный бандл), клиентский мод именно этой версии Minecraft.
     */
    private static List<ModManifest> discoverMods(Path gameDir, List<Path> classpath) {
        String prop = System.getProperty("corelix.mods", gameDir.resolve("mods").toString());
        List<ModManifest> all = new ArrayList<>();
        Path first = null;
        for (String part : prop.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (part.trim().isEmpty()) {
                continue;
            }
            Path dir = java.nio.file.Paths.get(part.trim()).toAbsolutePath().normalize();
            if (first == null) {
                first = dir;
            }
            all.addAll(ModDiscovery.discover(dir));
        }
        if (first != null && first.getParent() != null && Files.isDirectory(first.getParent().resolve("clients"))) {
            String mc = McVersion.detect(classpath);
            if (mc == null) {
                Log.warn("Minecraft version not detected (set -Dcorelix.mc), client mod is not loaded");
            } else {
                System.setProperty("corelix.mc", mc);
                Path cdir = first.getParent().resolve("clients").resolve(mc);
                if (Files.isDirectory(cdir)) {
                    all.addAll(ModDiscovery.discover(cdir));
                } else {
                    Log.warn("no Corelix client mod for Minecraft " + mc + " (vanilla optimizations only from core)");
                }
            }
        }
        if (System.getProperty("corelix.mc") == null) {
            String mc = McVersion.detect(classpath);
            if (mc != null) {
                System.setProperty("corelix.mc", mc);
            }
        }
        return all;
    }

    private static void initMod(ModManifest mod, Path gameDir, CorelixClassLoader loader) {
        Object instance;
        try {
            Class<?> cls = Class.forName(mod.entrypoint(), true, loader);
            instance = cls.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new ModLoadException("mod '" + mod.id() + "': failed to create entrypoint "
                    + mod.entrypoint() + " (" + e + ")");
        }
        if (!(instance instanceof CorelixMod)) {
            throw new ModLoadException("mod '" + mod.id() + "': " + mod.entrypoint()
                    + " does not implement dev.corelix.api.CorelixMod");
        }
        CorelixMod corelixMod = (CorelixMod) instance;
        Log.info("mod " + mod.id() + " " + mod.version());
        corelixMod.onInit(new ModContextImpl(mod.id(), gameDir, loader));
    }

    /**
     * Если моды объявили конфиги Mixin (ключ {@code mixins}), поднимает Mixin. Сам Mixin и наш сервис для него
     * лежат в папке libs (corelix-mixin-support.jar и sponge-mixin), поэтому грузятся только когда нужны.
     */
    private static void initMixin(CorelixClassLoader loader, List<ModManifest> mods) {
        List<String> configs = new ArrayList<>();
        for (ModManifest mod : mods) {
            configs.addAll(mod.mixins());
        }
        configs.addAll(EXTRA_MIXIN_CONFIGS);
        if (configs.isEmpty()) {
            return;
        }
        Class<?> bootstrap;
        try {
            bootstrap = Class.forName("dev.corelix.mixin.CorelixMixin", true, loader);
        } catch (ClassNotFoundException e) {
            throw new ModLoadException("mods declare Mixin configs " + configs
                    + ", but corelix-mixin-support.jar (with Mixin) is not in the libs folder");
        }
        try {
            bootstrap.getMethod("init", CorelixClassLoader.class, List.class).invoke(null, loader, configs);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            Log.error("Mixin initialization failed", cause);
            throw new ModLoadException("Mixin initialization failed: " + cause);
        } catch (ReflectiveOperationException e) {
            throw new ModLoadException("Mixin initialization failed: " + e);
        }
        Log.info("Mixin ready, configs: " + configs);
    }

    private static Path parseGameDir(String[] args) {
        for (int i = 0; i < args.length - 1; i++) {
            if ("--gameDir".equals(args[i])) {
                return java.nio.file.Paths.get(args[i + 1]).toAbsolutePath().normalize();
            }
        }
        return java.nio.file.Paths.get("").toAbsolutePath();
    }

    /** Элементы classpath JVM в исходном порядке (изменяемый список). */
    private static List<Path> classpathPaths() {
        List<Path> paths = new ArrayList<>();
        for (String entry : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
            if (!dev.corelix.api.Io.blank(entry)) {
                paths.add(java.nio.file.Paths.get(entry).toAbsolutePath().normalize());
            }
        }
        return paths;
    }

    /** Jar-библиотеки Corelix (ремаппер, позже Mixin и ASM). Они не лежат в classpath игры. */
    private static List<Path> discoverLibs(Path gameDir) {
        Path dir = java.nio.file.Paths.get(System.getProperty("corelix.libs",
                gameDir.resolve("corelix").resolve("libs").toString())).toAbsolutePath().normalize();
        List<Path> libs = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().forEach(libs::add);
            } catch (IOException e) {
                throw new ModLoadException("failed to read libs folder " + dir + ": " + e);
            }
        }
        Log.info("libs: " + libs.size() + " jar in " + dir);
        return libs;
    }

    private static List<URL> toUrls(List<Path> paths) {
        List<URL> urls = new ArrayList<>(paths.size());
        for (Path p : paths) {
            try {
                urls.add(p.toUri().toURL());
            } catch (MalformedURLException e) {
                Log.warn("skipped classpath entry: " + p + " (" + e + ")");
            }
        }
        return urls;
    }

    /** Читает PNG-иконку мода из его jar; любая ошибка значит «без иконки». */
    private static byte[] readIcon(ModManifest m) {
        if (m.icon() == null) {
            return null;
        }
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(m.path().toFile())) {
            java.util.zip.ZipEntry e = z.getEntry(m.icon());
            if (e == null || e.getSize() > 1_000_000) {
                return null;
            }
            try (java.io.InputStream in = z.getInputStream(e)) {
                return dev.corelix.api.Io.readAll(in);
            }
        } catch (Exception e) {
            return null;
        }
    }
}

package dev.corelix.installer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Установщик Corelix для официального лаунчера Minecraft (как установщик Fabric): кладёт файлы Corelix в папку игры,
 * создаёт версию {@code corelix-<mc>} (inheritsFrom ванильной, mainClass = CorelixMain) и профиль запуска.
 *
 * <p>Запуск: двойной щелчок по jar (окно) или {@code java -jar corelix-installer.jar --nogui [--dir папка] [--no-download]}.
 */
public final class Installer {
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    private Installer() {}

    public static void main(String[] args) {
        Path dir = null;
        boolean nogui = false;
        boolean download = true;
        boolean list = false;
        String tag = null;
        String mcOpt = null;
        boolean fabricore = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--dir": dir = Path.of(args[++i]); break;
                case "--nogui": nogui = true; break;
                case "--no-download": download = false; break;
                case "--list": list = true; break;
                case "--tag": tag = args[++i]; break;
                case "--mc": mcOpt = args[++i]; break;
                case "--fabricore": fabricore = true; break;
                case "--help":
                    System.out.println("java -jar corelix-installer.jar [--nogui] [--dir <папка .minecraft>] [--no-download] [--list] [--tag vX.Y.Z] [--mc 1.21.3] [--fabricore]");
                    return;
                default:
                    System.err.println("неизвестный параметр " + args[i]);
                    System.exit(2);
            }
        }
        if (mcOpt != null && tag == null && !list) {
            try {
                install(dir != null ? dir : defaultDir(), mcOpt, fabricore, download, System.out::println);
            } catch (Exception e) {
                System.err.println("Ошибка: " + e.getMessage());
                System.exit(1);
            }
            return;
        }
        if (list || tag != null) {
            try {
                List<Releases.Entry> all = Releases.fetch();
                if (list) {
                    for (Releases.Entry e : all) {
                        System.out.println(e.tag + "\t" + e.mc);
                    }
                    return;
                }
                for (Releases.Entry e : all) {
                    if (e.tag.equals(tag) && (mcOpt == null || e.mc.equals(mcOpt))) {
                        Releases.installOnline(e, dir != null ? dir : defaultDir(), fabricore, System.out::println);
                        return;
                    }
                }
                System.err.println("нет такой версии: " + tag + (mcOpt != null ? " / " + mcOpt : ""));
                System.exit(1);
            } catch (Exception e) {
                System.err.println("Ошибка: " + e.getMessage());
                System.exit(1);
            }
            return;
        }
        if (nogui || java.awt.GraphicsEnvironment.isHeadless()) {
            try {
                install(dir != null ? dir : defaultDir(), defaultMc(), fabricore, download, System.out::println);
            } catch (Exception e) {
                System.err.println("Ошибка: " + e.getMessage());
                System.exit(1);
            }
            return;
        }
        InstallerWindow.show(dir != null ? dir : defaultDir());
    }

    static Path defaultDir() {
        String os = System.getProperty("os.name", "").toLowerCase();
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appdata = System.getenv("APPDATA");
            return Path.of(appdata != null ? appdata : home, ".minecraft");
        }
        if (os.contains("mac")) {
            return Path.of(home, "Library", "Application Support", "minecraft");
        }
        return Path.of(home, ".minecraft");
    }

    /** Версии Minecraft, встроенные в этот jar. */
    static List<String> embeddedVersions() throws IOException {
        return Releases.parseVersions(resource("versions.txt"));
    }

    /** Версия по умолчанию: 1.21.3, если встроена, иначе первая из списка. */
    static String defaultMc() throws IOException {
        List<String> all = embeddedVersions();
        return all.contains("1.21.3") ? "1.21.3" : all.get(0);
    }

    /** Установки, встроенные в этот jar: по одной на версию Minecraft. */
    static List<Releases.Entry> embedded() throws IOException {
        String tag = resource("VERSION");
        List<Releases.Entry> out = new ArrayList<>();
        for (String mc : embeddedVersions()) {
            out.add(new Releases.Entry(tag, mc, null));
        }
        out.sort(Releases.ORDER);
        return out;
    }

    static boolean hasFabricore() {
        return Installer.class.getResource("/bundle/fabricore/corelix-fabricore.jar") != null;
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = Installer.class.getResourceAsStream("/bundle/" + name)) {
            if (in == null) {
                throw new IOException("в установщике нет файла bundle/" + name + " (jar собран неправильно)");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
    }

    private static void copyResource(String name, Path target) throws IOException {
        try (InputStream in = Installer.class.getResourceAsStream("/bundle/" + name)) {
            if (in == null) {
                throw new IOException("в установщике нет файла bundle/" + name);
            }
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Совместимость со старым вызовом (через рефлексию из других установщиков): версия по умолчанию, без FabriCore. */
    public static void install(Path mc, boolean download, Consumer<String> log) throws IOException, InterruptedException {
        install(mc, defaultMc(), false, download, log);
    }

    @SuppressWarnings("unchecked")
    public static void install(Path mc, String mcVersion, boolean fabricore, boolean download, Consumer<String> log)
            throws IOException, InterruptedException {
        String tag = resource("VERSION");
        if (!embeddedVersions().contains(mcVersion)) {
            throw new IOException("в этом установщике нет Minecraft " + mcVersion + " (есть: " + embeddedVersions() + ")");
        }
        String version = tag.startsWith("v") ? tag.substring(1) : tag;
        String id = "corelix-" + mcVersion;
        log.accept("Corelix " + tag + " для Minecraft " + mcVersion + ", папка: " + mc.toAbsolutePath());
        Files.createDirectories(mc);

        // 1. загрузчик как библиотека версии
        Path loaderJar = mc.resolve("libraries/dev/corelix/corelix-loader/" + version + "/corelix-loader-" + version + ".jar");
        copyResource("corelix-loader.jar", loaderJar);
        log.accept("Загрузчик: " + mc.relativize(loaderJar));

        // 2. файлы бандла (список в files.txt): libs -> corelix/libs, mods -> mods, clients/<mc> -> mods (только выбранная версия),
        // fabricore -> mods (по желанию). Всё остальное для других версий пропускается.
        Path mods = mc.resolve("mods");
        Files.createDirectories(mods);
        Files.deleteIfExists(mods.resolve("corelix-fabricore.jar"));
        Files.deleteIfExists(mods.resolve("corelix-client.jar"));
        for (String line : resource("files.txt").split("\\R")) {
            String f = line.trim();
            if (f.isEmpty()) {
                continue;
            }
            Path target;
            if (f.startsWith("libs/")) {
                target = mc.resolve("corelix").resolve(f);
            } else if (f.startsWith("clients/")) {
                if (!f.startsWith("clients/" + mcVersion + "/")) {
                    continue;
                }
                target = mods.resolve("corelix-client.jar");
            } else if (f.startsWith("fabricore/")) {
                if (!fabricore) {
                    continue;
                }
                target = mods.resolve("corelix-fabricore.jar");
            } else {
                target = mc.resolve(f);
            }
            copyResource(f, target);
        }
        log.accept("Файлы Corelix скопированы (mods, corelix/libs)" + (fabricore ? ", включая FabriCore" : ", FabriCore не установлен"));

        // 3. маппинги Mojang для ремапа клиента
        Path clientTxt = mc.resolve("corelix/mappings/client-" + mcVersion + ".txt");
        if (download) {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
            Map<String, Object> manifest = (Map<String, Object>) Json.parse(get(http, MANIFEST));
            String versionUrl = null;
            for (Object o : (List<Object>) manifest.get("versions")) {
                Map<String, Object> v = (Map<String, Object>) o;
                if (mcVersion.equals(v.get("id"))) {
                    versionUrl = (String) v.get("url");
                }
            }
            if (versionUrl == null) {
                throw new IOException("версия " + mcVersion + " не найдена в манифесте Mojang");
            }
            Map<String, Object> vjson = (Map<String, Object>) Json.parse(get(http, versionUrl));
            Map<String, Object> downloads = (Map<String, Object>) vjson.get("downloads");
            Map<String, Object> cm = (Map<String, Object>) downloads.get("client_mappings");
            if (cm == null) {
                throw new IOException("у версии " + mcVersion + " нет client_mappings");
            }
            Files.createDirectories(clientTxt.getParent());
            HttpResponse<Path> r = http.send(HttpRequest.newBuilder(URI.create((String) cm.get("url"))).build(),
                    HttpResponse.BodyHandlers.ofFile(clientTxt));
            if (r.statusCode() != 200) {
                throw new IOException("не удалось скачать маппинги Mojang: HTTP " + r.statusCode());
            }
            log.accept("Маппинги Mojang скачаны: " + mc.relativize(clientTxt));
        } else {
            log.accept("Пропущено скачивание маппингов (--no-download), положите client-" + mcVersion + ".txt в corelix/mappings");
        }

        // 4. версия
        String now = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        Map<String, Object> ver = new LinkedHashMap<>();
        ver.put("id", id);
        ver.put("inheritsFrom", mcVersion);
        ver.put("type", "release");
        ver.put("time", now);
        ver.put("releaseTime", now);
        ver.put("mainClass", "dev.corelix.loader.CorelixMain");
        Map<String, Object> lib = new LinkedHashMap<>();
        lib.put("name", "dev.corelix:corelix-loader:" + version);
        ver.put("libraries", new ArrayList<>(List.of(lib)));
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("game", new ArrayList<>());
        args.put("jvm", new ArrayList<>(List.of(
                "-Dcorelix.mappings=${game_directory}/corelix/mappings/client-" + mcVersion + ".txt",
                "-Dcorelix.libs=${game_directory}/corelix/libs",
                "-Dcorelix.mc=" + mcVersion)));
        ver.put("arguments", args);
        Path vdir = mc.resolve("versions").resolve(id);
        Files.createDirectories(vdir);
        Files.writeString(vdir.resolve(id + ".json"), Json.write(ver), StandardCharsets.UTF_8);
        log.accept("Версия: versions/" + id);

        // 5. профиль в launcher_profiles.json
        Path profiles = mc.resolve("launcher_profiles.json");
        if (!Files.isRegularFile(profiles)) {
            log.accept("launcher_profiles.json не найден: запустите официальный лаунчер один раз и повторите установку, "
                    + "либо выберите версию " + id + " вручную.");
            return;
        }
        Map<String, Object> root = (Map<String, Object>) Json.parse(Files.readString(profiles, StandardCharsets.UTF_8));
        Map<String, Object> map = (Map<String, Object>) root.computeIfAbsent("profiles", k -> new LinkedHashMap<String, Object>());
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", "Corelix " + mcVersion);
        p.put("type", "custom");
        p.put("created", now);
        p.put("lastUsed", now);
        p.put("icon", profileIcon());
        p.put("lastVersionId", id);
        map.put(id, p);
        Files.copy(profiles, mc.resolve("launcher_profiles.json.bak"), StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(profiles, Json.write(root), StandardCharsets.UTF_8);
        log.accept("Профиль «Corelix " + mcVersion + "» добавлен (копия: launcher_profiles.json.bak). Готово.");
    }

    /** Иконка профиля (data URI) из ресурса установщика; запасной вариант - стандартная иконка лаунчера. */
    private static String profileIcon() {
        try (java.io.InputStream in = Installer.class.getResourceAsStream("/corelix-icon.png")) {
            if (in == null) {
                return "Furnace";
            }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
            }
            return "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            return "Furnace";
        }
    }

    private static String get(HttpClient http, String url) throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new IOException("HTTP " + r.statusCode() + " для " + url);
        }
        return r.body();
    }
}

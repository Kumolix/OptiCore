package dev.corelix.core;

import dev.corelix.api.ModContext;
import dev.corelix.api.Platform;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Конфиг {@code config/corelix.properties}. Если файла нет, создаётся с комментариями. */
public final class CoreConfig {
    private static final String TEMPLATE =
            "# Corelix Core\n" +
            "# profile: auto | mobile | desktop (auto = определить по окружению; pojav = mobile)\n" +
            "profile=auto\n" +
            "# executor.threads: число рабочих потоков, auto = по профилю и числу ядер\n" +
            "executor.threads=auto\n" +
            "# gc.monitor: писать в лог паузы сборщика мусора и занятость кучи\n" +
            "gc.monitor=true\n" +
            "# gc.monitor.interval: период проверки, секунды\n" +
            "gc.monitor.interval=10\n" +
            "# profiler: раз в период печатать в лог время кадров, обработку чанков и паузы GC (строки PROFILE)\n" +
            "profiler=true\n" +
            "profiler.interval=10\n" +
            "# chunk.unload.delay: выгружать ненужный чанк через N секунд после того, как он стал ненужным (0 = как в ванили)\n" +
            "chunk.unload.delay=5\n" +
            "# chunk.unload.budget: сколько чанков за тик выгружать после истечения задержки (очередь, а не пачка)\n" +
            "chunk.unload.budget=2\n" +
            "# worker.threads: число фоновых потоков игры (генерация, меши, ввод-вывод). auto = на телефоне половина ядер\n" +
            "# (меньше одновременной аллокации и пауз GC), на ПК как в ваниле. Нужен перезапуск.\n" +
            "worker.threads=auto\n" +
            "# simulation.distance.max: потолок дальности симуляции во встроенном сервере в чанках (auto = на телефоне 8,\n" +
            "# на ПК без ограничения; 0 = без ограничения). Влияет на тики мобов и сущностей. Действует при входе в мир.\n" +
            "simulation.distance.max=auto\n" +
            "# crash.assistant: при крахе печатать в лог разбор причины и писать crash-reports/corelix-last-crash.txt\n" +
            "crash.assistant=true\n" +
            "# heap.tuning: куча растёт быстрее и не сжимается (меньше полных сборок мусора при заполненной на треть куче)\n" +
            "heap.tuning=true\n" +
            "# culling.entities: не рисовать сущности (мобы, предметы, рамки), закрытые от камеры полными блоками\n" +
            "culling.entities=true\n" +
            "# lod.percent: какая доля дальности (32 чанка) рисуется упрощённо (LOD): off, 10, 25, 50, 75, 90 (90 = 30 из 32)\n" +
            "lod.percent=off\n" +
            "# lod.total: полная дальность в чанках (настоящие + LOD): 32, 48, 64, 96, 120\n" +
            "lod.total=32\n" +
            "# lod.detail: standard (клетка LOD 4x4 блока) или high (2x2 блока, в 4 раза больше данных). Нужен перезапуск\n" +
            "lod.detail=standard\n" +
            "# mobai.throttle: далёкие мобы думают реже (в дальней половине прорисовки раз в 4 тика, за её пределами раз в 16)\n" +
            "mobai.throttle=true\n";

    private final Properties props;

    private static volatile CoreConfig current;
    private final Path file;

    private CoreConfig(Properties props, Path file) {
        this.props = props;
        this.file = file;
    }

    /** Загруженный конфиг (null до инициализации ядра). */
    public static CoreConfig current() {
        return current;
    }

    public String get(String key, String def) {
        return props.getProperty(key, def).trim();
    }

    /**
     * Меняет значение и сразу пишет в файл, сохраняя комментарии и остальные строки.
     * Настройки выгрузки чанков применяются на лету; остальные при следующем запуске.
     */
    public synchronized void set(String key, String value) {
        props.setProperty(key, value);
        try {
            java.util.List<String> lines = Files.exists(file)
                    ? new java.util.ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8))
                    : new java.util.ArrayList<>();
            boolean found = false;
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i).trim();
                if (!l.startsWith("#") && l.startsWith(key + "=")) {
                    lines.set(i, key + "=" + value);
                    found = true;
                }
            }
            if (!found) {
                lines.add(key + "=" + value);
            }
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // настройка всё равно действует до конца сессии
        }
        ChunkUnload.configure(chunkUnloadDelaySeconds(), chunkUnloadBudget());
        EntityCulling.configure(cullingEntities());
        LodSettings.configure(lodPercent(), lodTotal());
        MobAiThrottle.configure(mobAiThrottle());
    }

    public static CoreConfig load(ModContext ctx) {
        Path file = ctx.configDir().resolve("corelix.properties");
        Properties props = new Properties();
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                Files.write(file, TEMPLATE.getBytes(StandardCharsets.UTF_8));
                ctx.info("created config " + file);
            }
            try (InputStream in = Files.newInputStream(file);
                    Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
                props.load(reader);
            }
        } catch (IOException e) {
            ctx.warn("failed to read config, using defaults: " + e);
        }
        CoreConfig c = new CoreConfig(props, file);
        current = c;
        return c;
    }

    public Platform platform(Platform detected) {
        Platform forced = Platform.parse(props.getProperty("profile", "auto"));
        return forced != null ? forced : detected;
    }

    public int threads(Platform platform) {
        String v = props.getProperty("executor.threads", "auto").trim();
        if (!v.equalsIgnoreCase("auto")) {
            try {
                return Math.max(1, Integer.parseInt(v));
            } catch (NumberFormatException ignored) {
                // падаем на авто-значение
            }
        }
        int cores = Runtime.getRuntime().availableProcessors();
        // На телефоне render- и game-поток уже занимают ядра, а мелкие ядра big.LITTLE слабы: берём меньше.
        return platform == Platform.MOBILE
                ? Math.max(1, Math.min(3, cores / 2))
                : Math.max(1, Math.min(8, cores - 2));
    }

    public boolean gcMonitor() {
        return Boolean.parseBoolean(props.getProperty("gc.monitor", "true").trim());
    }

    public int gcMonitorIntervalSeconds() {
        try {
            return Math.max(1, Integer.parseInt(props.getProperty("gc.monitor.interval", "10").trim()));
        } catch (NumberFormatException e) {
            return 10;
        }
    }

    public boolean profiler() {
        return Boolean.parseBoolean(props.getProperty("profiler", "true").trim());
    }

    public int profilerIntervalSeconds() {
        try {
            return Math.max(2, Integer.parseInt(props.getProperty("profiler.interval", "10").trim()));
        } catch (NumberFormatException e) {
            return 10;
        }
    }

    public double chunkUnloadDelaySeconds() {
        try {
            return Math.max(0, Double.parseDouble(props.getProperty("chunk.unload.delay", "5").trim()));
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    public int chunkUnloadBudget() {
        try {
            return Math.max(1, Integer.parseInt(props.getProperty("chunk.unload.budget", "2").trim()));
        } catch (NumberFormatException e) {
            return 2;
        }
    }

    public String lodDetail() {
        return props.getProperty("lod.detail", "standard").trim();
    }

    public boolean mobAiThrottle() {
        return !props.getProperty("mobai.throttle", "true").trim().equalsIgnoreCase("false");
    }

    public String lodTotal() {
        return props.getProperty("lod.total", "32").trim();
    }

    public String lodPercent() {
        return props.getProperty("lod.percent", "off").trim();
    }

    /** Число фоновых потоков или 0, если оставить решение игре. */
    public int workerThreads(Platform platform, int cores) {
        String v = props.getProperty("worker.threads", "auto").trim();
        if (v.equalsIgnoreCase("auto")) {
            return platform == Platform.MOBILE ? Math.max(2, cores / 2) : 0;
        }
        try {
            return Math.max(0, Integer.parseInt(v));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Потолок дальности симуляции или 0 (без ограничения). */
    public int simulationDistanceMax(Platform platform) {
        String v = props.getProperty("simulation.distance.max", "auto").trim();
        if (v.equalsIgnoreCase("auto")) {
            return platform == Platform.MOBILE ? 8 : 0;
        }
        try {
            return Math.max(0, Integer.parseInt(v));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public boolean heapTuning() {
        return Boolean.parseBoolean(props.getProperty("heap.tuning", "true").trim());
    }

    public boolean cullingEntities() {
        return Boolean.parseBoolean(props.getProperty("culling.entities", "true").trim());
    }

    public boolean crashAssistant() {
        return Boolean.parseBoolean(props.getProperty("crash.assistant", "true").trim());
    }
}

package dev.corelix.client.lod;

import dev.corelix.core.LodColors;
import dev.corelix.core.LodSettings;
import dev.corelix.core.LodStore;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.ArrayList;
import java.util.List;

/**
 * Для встроенного сервера: заполняет LOD для чанков, которые ещё не загружены, не генерируя сами чанки.
 * Высота берётся из шума генератора (одна колонка за раз), цвет из биома. Работает короткими порциями на потоке сервера.
 */
public final class LodSampler {
    /** Дальше этого расстояния (в чанках) берём 2x2 точки вместо 4x4 и дублируем: горы появляются в ~3 раза быстрее. */
    private static final int COARSE_FROM = 12;
    /** Дальше этого расстояния одна выборка на весь чанк (клетки в мешере всё равно склеиваются). */
    private static final int COARSEST_FROM = 40;

    private record Target(MinecraftServer server, ServerLevel level, int px, int pz, int real) {}

    private static volatile Target target;
    private static Thread worker;
    private static List<long[]> queue = new ArrayList<>();
    private static int index;
    private static int baseX = Integer.MIN_VALUE;
    private static int baseZ = Integer.MIN_VALUE;
    private static int baseReal = -1;

    private LodSampler() {}

    /** Тик сервера: только сообщает рабочему потоку, где игрок. Сама выборка идёт в отдельном потоке и тик не тормозит. */
    public static void tick(MinecraftServer server, java.util.function.BooleanSupplier hasTimeLeft) {
        if (!LodClient.active()) {
            target = null;
            return;
        }
        ServerLevel level = server.overworld();
        ServerPlayer player = null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level) {
                player = p;
                break;
            }
        }
        if (player == null) {
            return;
        }
        ChunkPos pc = player.chunkPosition();
        target = new Target(server, level, pc.x, pc.z, LodSettings.realDistance());
        if (worker == null || !worker.isAlive()) {
            Thread t = new Thread(LodSampler::run, "Corelix-LOD-sampler");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            worker = t;
            t.start();
        }
    }

    private static void run() {
        boolean reported = false;
        while (true) {
            Target t = target;
            try {
                if (t == null || !t.server().isRunning()) {
                    target = null;
                    queue = new ArrayList<>();
                    baseReal = -1;
                    Thread.sleep(250);
                    continue;
                }
                if (baseReal != t.real() || Math.abs(t.px() - baseX) >= 3 || Math.abs(t.pz() - baseZ) >= 3) {
                    rebuildQueue(t.px(), t.pz(), t.real());
                }
                if (index >= queue.size()) {
                    Thread.sleep(100);
                    continue;
                }
                LodStore store = LodStore.of(LodClient.OVERWORLD);
                ServerLevel level = t.level();
                ChunkGenerator gen = level.getChunkSource().getGenerator();
                RandomState random = level.getChunkSource().randomState();
                for (int n = 0; n < 8 && index < queue.size(); n++) {
                    long[] c = queue.get(index++);
                    int cx = (int) c[0];
                    int cz = (int) c[1];
                    if (!store.has(cx, cz)) {
                        int d = Math.max(Math.abs(cx - baseX), Math.abs(cz - baseZ));
                        store.put(cx, cz, sample(level, gen, random, cx, cz, step(d)));
                    }
                }
                // уступаем ядро игре: LOD не должен отнимать время у основных потоков
                Thread.sleep(0, 200_000);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                if (!reported) {
                    reported = true;
                    System.err.println("[corelix] LOD sampler error: " + e);
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }

    private static void rebuildQueue(int px, int pz, int real) {
        baseX = px;
        baseZ = pz;
        baseReal = real;
        List<long[]> q = new ArrayList<>();
        int total = LodSettings.total();
        int from = Math.max(0, real - 2);
        for (int dz = -total; dz <= total; dz++) {
            for (int dx = -total; dx <= total; dx++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d >= from) {
                    q.add(new long[] {px + dx, pz + dz, (long) dx * dx + (long) dz * dz});
                }
            }
        }
        q.sort((x, y) -> Long.compare(x[2], y[2]));
        queue = q;
        index = 0;
    }

    /** Шаг выборки в клетках: вблизи каждая клетка, дальше реже (целевой размер клетки 4/8/16 блоков). */
    private static int step(int d) {
        int c = LodStore.cell();
        int target = d >= COARSEST_FROM ? 16 : d >= COARSE_FROM ? 8 : c;
        return Math.max(1, target / c);
    }

    private static LodStore.Cell sample(ServerLevel level, ChunkGenerator gen, RandomState random, int cx, int cz, int step) {
        LodStore.Cell cell = new LodStore.Cell();
        int g = LodStore.GRID;
        int cb = LodStore.cell();
        int sea = gen.getSeaLevel();
        int[] top = new int[g * g];
        boolean[] wat = new boolean[g * g];
        Holder<?>[] bio = new Holder<?>[g * g];
        for (int j = 0; j < g; j += step) {
            for (int i = 0; i < g; i += step) {
                int x = cx * 16 + i * cb + step * cb / 2;
                int z = cz * 16 + j * cb + step * cb / 2;
                int t = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                boolean water = false;
                if (t <= sea + 1) {
                    int floor = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                    water = floor < t;
                }
                Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(x >> 2, t >> 2, z >> 2, random.sampler());
                for (int dj = 0; dj < step; dj++) {
                    for (int di = 0; di < step; di++) {
                        int k = (j + dj) * g + i + di;
                        top[k] = t;
                        wat[k] = water;
                        bio[k] = biome;
                    }
                }
            }
        }
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int k = j * g + i;
                // крутизна: максимальный перепад до соседних точек внутри чанка (на шаг выборки)
                int slope = 0;
                if (i >= step) slope = Math.max(slope, Math.abs(top[k] - top[k - step]));
                if (i < g - step) slope = Math.max(slope, Math.abs(top[k] - top[k + step]));
                if (j >= step) slope = Math.max(slope, Math.abs(top[k] - top[k - g * step]));
                if (j < g - step) slope = Math.max(slope, Math.abs(top[k] - top[k + g * step]));
                @SuppressWarnings("unchecked")
                Holder<Biome> b = (Holder<Biome>) bio[k];
                int x = cx * 16 + i * cb + cb / 2;
                int z = cz * 16 + j * cb + cb / 2;
                cell.height[k] = (short) top[k];
                cell.rgb[k] = color(b, top[k], wat[k], x, z, slope * 4 / (step * cb));
            }
        }
        return cell;
    }

    private static int color(Holder<Biome> holder, int top, boolean water, int x, int z, int slope) {
        Biome biome = holder.value();
        if (water) {
            return LodColors.WATER;
        }
        if (holder.is(BiomeTags.IS_BEACH) || holder.is(Biomes.DESERT)) {
            return LodColors.tone(0xE0D6A0) + 0x101010;
        }
        if (holder.is(BiomeTags.IS_BADLANDS)) {
            return LodColors.tone(0xB5651D);
        }
        float temp = biome.getBaseTemperature();
        boolean snowy = temp < 0.1f || (top > 120 && temp < 0.3f);
        if (snowy) {
            return LodColors.tone(0xF0F4F4);
        }
        int base = LodColors.tone(biome.getGrassColor(x, z) & 0xFFFFFF);
        int forest = holder.is(BiomeTags.IS_FOREST) || holder.is(BiomeTags.IS_TAIGA) ? 60
                : holder.is(BiomeTags.IS_JUNGLE) ? 80 : 0;
        if (forest > 0) {
            // доля кроны: ровная смесь вместо точек, иначе далёкий лес выглядит рассыпанным горохом
            base = LodColors.mix(base, LodColors.canopy(biome.getFoliageColor()), forest / 100f);
        }
        if (top > 95 && holder.is(BiomeTags.IS_MOUNTAIN)) {
            base = LodColors.tone(0x8A8A8A);
        }
        // крутизна плавно переводит траву в землю или камень (без резкого порога, иначе пестрит как шахматка)
        float steep = Math.max(0f, Math.min(1f, (slope - 2) / 3f));
        if (steep > 0f) {
            base = LodColors.mix(base, LodColors.tone(top > 90 ? 0x7C7C7C : 0x6E5238), steep * 0.8f);
        }
        return LodColors.jitter(base, x, z);
    }
}

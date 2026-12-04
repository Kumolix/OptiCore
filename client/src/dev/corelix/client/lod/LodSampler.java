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
    /** Бюджет за тик, если серверу некогда (иначе тик растянется). */
    private static final long BUDGET_NANOS = 1_000_000L;
    /** Бюджет, пока тик укладывается в 50 мс и у сервера есть запас. */
    private static final long BUDGET_SPARE_NANOS = 8_000_000L;
    /** Дальше этого расстояния (в чанках) берём 2x2 точки вместо 4x4 и дублируем: горы появляются в ~3 раза быстрее. */
    private static final int COARSE_FROM = 12;
    /** Дальше этого расстояния одна выборка на весь чанк (клетки в мешере всё равно склеиваются). */
    private static final int COARSEST_FROM = 40;

    private static List<long[]> queue = new ArrayList<>();
    private static int index;
    private static int baseX = Integer.MIN_VALUE;
    private static int baseZ = Integer.MIN_VALUE;
    private static int baseReal = -1;

    private LodSampler() {}

    public static void tick(MinecraftServer server, java.util.function.BooleanSupplier hasTimeLeft) {
        if (!LodClient.active()) {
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
        int real = LodSettings.realDistance();
        if (baseReal != real || Math.abs(pc.x - baseX) >= 3 || Math.abs(pc.z - baseZ) >= 3) {
            rebuildQueue(pc.x, pc.z, real);
        }
        LodStore store = LodStore.of(LodClient.OVERWORLD);
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        RandomState random = level.getChunkSource().randomState();
        long start = System.nanoTime();
        long deadline = start + BUDGET_NANOS;
        long spare = start + BUDGET_SPARE_NANOS;
        while (index < queue.size()) {
            long now = System.nanoTime();
            if (now >= deadline && (now >= spare || !hasTimeLeft.getAsBoolean())) {
                break;
            }
            long[] c = queue.get(index++);
            int cx = (int) c[0];
            int cz = (int) c[1];
            if (!store.has(cx, cz)) {
                int d = Math.max(Math.abs(cx - baseX), Math.abs(cz - baseZ));
                store.put(cx, cz, sample(level, gen, random, cx, cz, step(d)));
            }
        }
    }

    private static void rebuildQueue(int px, int pz, int real) {
        baseX = px;
        baseZ = pz;
        baseReal = real;
        index = 0;
        queue = new ArrayList<>();
        int total = LodSettings.total();
        int from = Math.max(0, real - 2);
        for (int dz = -total; dz <= total; dz++) {
            for (int dx = -total; dx <= total; dx++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d >= from) {
                    queue.add(new long[] {px + dx, pz + dz, (long) dx * dx + (long) dz * dz});
                }
            }
        }
        queue.sort((a, b) -> Long.compare(a[2], b[2]));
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
        if (!snowy && slope >= 4) {
            // крутой склон: в настоящем мире там голый камень или земля, а не трава
            return LodColors.tone(top > 90 ? 0x7C7C7C : 0x6E5238);
        }
        if (!snowy && slope >= 3) {
            return LodColors.tone(0x6E5238);
        }
        if (temp < 0.1f || (top > 120 && temp < 0.3f)) {
            return LodColors.tone(0xF0F4F4);
        }
        if (top > 95 && holder.is(BiomeTags.IS_MOUNTAIN)) {
            return LodColors.tone(0x8A8A8A);
        }
        int forest = holder.is(BiomeTags.IS_FOREST) || holder.is(BiomeTags.IS_TAIGA) ? 70
                : holder.is(BiomeTags.IS_JUNGLE) ? 90 : 0;
        if (forest > 0 && LodColors.treeAt(x, z, forest)) {
            return LodColors.jitter(LodColors.canopy(biome.getFoliageColor()), x, z);
        }
        return LodColors.jitter(LodColors.tone(biome.getGrassColor(x, z) & 0xFFFFFF), x, z);
    }
}

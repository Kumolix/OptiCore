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
    /** Сколько наносекунд за тик можно потратить. */
    private static final long BUDGET_NANOS = 1_500_000L;

    private static List<long[]> queue = new ArrayList<>();
    private static int index;
    private static int baseX = Integer.MIN_VALUE;
    private static int baseZ = Integer.MIN_VALUE;
    private static int baseReal = -1;

    private LodSampler() {}

    public static void tick(MinecraftServer server) {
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
        long deadline = System.nanoTime() + BUDGET_NANOS;
        while (index < queue.size() && System.nanoTime() < deadline) {
            long[] c = queue.get(index++);
            int cx = (int) c[0];
            int cz = (int) c[1];
            if (!store.has(cx, cz)) {
                store.put(cx, cz, sample(level, gen, random, cx, cz));
            }
        }
    }

    private static void rebuildQueue(int px, int pz, int real) {
        baseX = px;
        baseZ = pz;
        baseReal = real;
        index = 0;
        queue = new ArrayList<>();
        int total = LodSettings.TOTAL;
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

    private static LodStore.Cell sample(ServerLevel level, ChunkGenerator gen, RandomState random, int cx, int cz) {
        LodStore.Cell cell = new LodStore.Cell();
        int g = LodStore.GRID;
        int sea = gen.getSeaLevel();
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int x = cx * 16 + i * 4 + 2;
                int z = cz * 16 + j * 4 + 2;
                int top = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                boolean water = false;
                if (top <= sea + 1) {
                    int floor = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                    water = floor < top;
                }
                Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(x >> 2, top >> 2, z >> 2, random.sampler());
                cell.height[j * g + i] = (short) top;
                cell.rgb[j * g + i] = color(biome, top, water, x, z);
            }
        }
        return cell;
    }

    private static int color(Holder<Biome> holder, int top, boolean water, int x, int z) {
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
        if (temp < 0.1f || (top > 120 && temp < 0.3f)) {
            return LodColors.tone(0xF0F4F4);
        }
        if (top > 95 && holder.is(BiomeTags.IS_MOUNTAIN)) {
            return LodColors.tone(0x8A8A8A);
        }
        return LodColors.tone(biome.getGrassColor(x, z) & 0xFFFFFF);
    }
}

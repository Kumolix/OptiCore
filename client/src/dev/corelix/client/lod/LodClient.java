package dev.corelix.client.lod;

import dev.corelix.core.LodColors;
import dev.corelix.core.LodSettings;
import dev.corelix.core.LodStore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Общая логика LOD на клиенте: когда он включён, какие расстояния использовать, как запоминать загруженные чанки. */
public final class LodClient {
    public static final String OVERWORLD = "minecraft:overworld";

    private LodClient() {}

    /** LOD работает, только если выбран процент и игрок в верхнем мире. */
    public static boolean active() {
        if (LodSettings.percent() == 0) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
    }

    /** Настоящая дальность чанков с учётом LOD (не больше выбранной игроком). */
    public static int real(int vanilla) {
        return active() ? Math.min(vanilla, LodSettings.realDistance()) : vanilla;
    }

    /** Дальность для тумана и дальней плоскости: настоящие чанки плюс LOD. */
    public static int far(int vanilla) {
        return active() ? Math.max(vanilla, LodSettings.total()) : vanilla;
    }

    /** Листва, брёвна и растения: не земля. */
    private static boolean isCover(BlockState state) {
        return state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                || state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(BlockTags.FLOWERS)
                || state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()
                && state.getFluidState().isEmpty();
    }

    /** Настоящий цвет блока: оттенок биома (трава, листва) если он есть, иначе цвет карты. */
    private static int tint(LevelChunk chunk, BlockState state, BlockPos pos, int fallback) {
        if (chunk.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel cl) {
            int c = Minecraft.getInstance().getBlockColors().getColor(state, cl, pos, 0);
            if (c != -1) {
                // у текстуры травы серая основа: тон берём из LodColors.tone
                return c & 0xFFFFFF;
            }
        }
        MapColor mc = state.getMapColor(chunk, pos);
        return mc == MapColor.NONE ? fallback : mc.col;
    }

    /** Запоминает поверхность только что загруженного чанка (точные данные, лучше сэмплера сервера). */
    public static void capture(LevelChunk chunk) {
        if (LodSettings.percent() == 0 || chunk.getLevel().dimension() != Level.OVERWORLD) {
            return;
        }
        ChunkPos cp = chunk.getPos();
        int g = LodStore.GRID;
        int cb = LodStore.cell();
        LodStore.Cell cell = new LodStore.Cell();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int lx = i * cb + cb / 2;
                int lz = j * cb + cb / 2;
                int h = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                int y = h - 1;
                int minY = chunk.getMinY();
                pos.set(cp.getMinBlockX() + lx, y, cp.getMinBlockZ() + lz);
                BlockState state = chunk.getBlockState(pos);
                // спускаемся сквозь кроны, стволы и траву до настоящей земли, иначе LOD повиснет в воздухе над деревьями
                int guard = 0;
                int canopy = -1;
                while (y > minY && guard++ < 48 && isCover(state)) {
                    if (canopy < 0 && state.is(BlockTags.LEAVES)) {
                        canopy = tint(chunk, state, pos, 0x3E7A2A);
                    }
                    y--;
                    pos.setY(y);
                    state = chunk.getBlockState(pos);
                }
                h = y + 1;
                int rgb;
                if (state.getFluidState().is(FluidTags.WATER)) {
                    rgb = LodColors.WATER;
                } else {
                    int base = tint(chunk, state, pos, 0x7FB238);
                    rgb = LodColors.tone(base);
                    if (canopy >= 0) {
                        rgb = LodColors.canopy(canopy); // сверху настоящая крона, как в мире
                    }
                }
                rgb = LodColors.jitter(rgb, cp.getMinBlockX() + lx, cp.getMinBlockZ() + lz);
                cell.height[j * g + i] = (short) h;
                cell.rgb[j * g + i] = rgb;
            }
        }
        LodStore.of(OVERWORLD).put(cp.x, cp.z, cell);
    }
}

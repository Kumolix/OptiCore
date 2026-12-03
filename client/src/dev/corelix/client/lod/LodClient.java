package dev.corelix.client.lod;

import dev.corelix.core.LodSettings;
import dev.corelix.core.LodStore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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
        return active() ? Math.max(vanilla, LodSettings.TOTAL) : vanilla;
    }

    /** Запоминает поверхность только что загруженного чанка (точные данные, лучше сэмплера сервера). */
    public static void capture(LevelChunk chunk) {
        if (LodSettings.percent() == 0 || chunk.getLevel().dimension() != Level.OVERWORLD) {
            return;
        }
        ChunkPos cp = chunk.getPos();
        int g = LodStore.GRID;
        LodStore.Cell cell = new LodStore.Cell();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int lx = i * 4 + 1;
                int lz = j * 4 + 1;
                int h = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                int y = h - 1;
                pos.set(cp.getMinBlockX() + lx, y, cp.getMinBlockZ() + lz);
                BlockState state = chunk.getBlockState(pos);
                MapColor mc = state.getMapColor(chunk, pos);
                int rgb = mc == MapColor.NONE ? 0x7FB238 : mc.col;
                cell.height[j * g + i] = (short) h;
                cell.rgb[j * g + i] = rgb;
            }
        }
        LodStore.of(OVERWORLD).put(cp.x, cp.z, cell);
    }
}

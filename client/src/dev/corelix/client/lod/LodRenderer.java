package dev.corelix.client.lod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.buffers.BufferUsage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.corelix.core.LodMesher;
import dev.corelix.core.LodSettings;
import dev.corelix.core.LodStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Рисует LOD: по одному буферу вершин на регион 8x8 чанков, строятся понемногу по мере появления данных. */
public final class LodRenderer {
    private static final int REGION_BLOCKS = LodMesher.REGION * 16;
    /** Сколько регионов пересобираем за кадр. */
    private static final int BUILDS_PER_FRAME = 2;

    private static final class Region {
        VertexBuffer buffer;
        int version = -1;
        int camX = Integer.MIN_VALUE;
        int camZ = Integer.MIN_VALUE;
        int exclude = -2;
    }

    private static final Map<Long, Region> REGIONS = new HashMap<>();
    private static LodStore current;

    private LodRenderer() {}

    public static void render(double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
        if (!LodClient.active()) {
            release();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer.getMainCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.WATER) {
            return; // под водой далёкая суша без поверхности воды выглядит как парящий остров
        }
        LodStore store = LodStore.of(LodClient.OVERWORLD);
        if (store != current) {
            release();
            current = store;
        }
        int camChunkX = Math.floorDiv((int) Math.floor(camX), 16);
        int camChunkZ = Math.floorDiv((int) Math.floor(camZ), 16);
        int real = LodClient.real(mc.options.getEffectiveRenderDistance());
        // чанки внутри настоящей дальности LOD не рисует: там и так настоящая местность
        int exclude = real - 1;

        // пересборка изменившихся регионов
        int built = 0;
        for (Long key : store.regionKeys()) {
            Region r = REGIONS.computeIfAbsent(key, k -> new Region());
            int v = store.version(key);
            boolean stale = r.version != v
                    || (touchesZone(LodStore.keyX(key), LodStore.keyZ(key), camChunkX, camChunkZ, exclude)
                            && (r.camX != camChunkX || r.camZ != camChunkZ || r.exclude != exclude));
            if (stale && built < BUILDS_PER_FRAME) {
                rebuild(store, key, r, v, camChunkX, camChunkZ, exclude);
                built++;
            }
        }

        // LOD без освещения: подстраиваем яркость под время суток
        float day = Math.max(0f, Math.min(1f, (float) Math.cos(mc.level.getTimeOfDay(1.0f) * Math.PI * 2.0) * 2.0f + 0.2f));
        float light = 0.22f + 0.78f * day;
        RenderSystem.setShaderColor(light, light, light, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        CompiledShaderProgram shader = RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        if (shader != null) {
            for (Map.Entry<Long, Region> e : REGIONS.entrySet()) {
                Region r = e.getValue();
                if (r.buffer == null) {
                    continue;
                }
                int rx = LodStore.keyX(e.getKey());
                int rz = LodStore.keyZ(e.getKey());
                if (fullyReal(rx, rz, camChunkX, camChunkZ, real)) {
                    continue;
                }
                if (culled(modelView, projection, rx * REGION_BLOCKS + REGION_BLOCKS / 2 - camX, 70 - camY,
                        rz * REGION_BLOCKS + REGION_BLOCKS / 2 - camZ)) {
                    continue;
                }
                Matrix4f m = new Matrix4f(modelView).translate(
                        (float) (rx * REGION_BLOCKS - camX), (float) -camY, (float) (rz * REGION_BLOCKS - camZ));
                r.buffer.bind();
                r.buffer.drawWithShader(m, projection, shader);
            }
            VertexBuffer.unbind();
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableCull();
    }

    /** Грубое отсечение региона по пирамиде видимости: сфера радиуса 150 блоков вокруг центра региона. */
    private static boolean culled(Matrix4f modelView, Matrix4f projection, double dx, double dy, double dz) {
        final double radius = 150.0;
        double vx = modelView.m00() * dx + modelView.m10() * dy + modelView.m20() * dz;
        double vy = modelView.m01() * dx + modelView.m11() * dy + modelView.m21() * dz;
        double vz = modelView.m02() * dx + modelView.m12() * dy + modelView.m22() * dz;
        double depth = -vz;
        if (depth < -radius) {
            return true;
        }
        double tx = 1.0 / projection.m00();
        double ty = 1.0 / projection.m11();
        double w = Math.max(depth, 0.0);
        return Math.abs(vx) > w * tx + radius * 1.5 || Math.abs(vy) > w * ty + radius * 1.5;
    }

    /** Есть ли в регионе чанки у границы зоны исключения (только они меняются при движении камеры). */
    private static boolean touchesZone(int rx, int rz, int camX, int camZ, int exclude) {
        int minX = rx * LodMesher.REGION;
        int maxX = minX + LodMesher.REGION - 1;
        int minZ = rz * LodMesher.REGION;
        int maxZ = minZ + LodMesher.REGION - 1;
        int near = Math.max(Math.max(minX - camX, camX - maxX), Math.max(minZ - camZ, camZ - maxZ));
        return near <= exclude + 1;
    }

    /** Весь регион внутри настоящих чанков: LOD там всё равно закрыт, не рисуем. */
    private static boolean fullyReal(int rx, int rz, int camX, int camZ, int real) {
        int minX = rx * LodMesher.REGION;
        int maxX = minX + LodMesher.REGION - 1;
        int minZ = rz * LodMesher.REGION;
        int maxZ = minZ + LodMesher.REGION - 1;
        int far = Math.max(Math.max(Math.abs(minX - camX), Math.abs(maxX - camX)),
                Math.max(Math.abs(minZ - camZ), Math.abs(maxZ - camZ)));
        return far <= real - 1;
    }

    private static void rebuild(LodStore store, long key, Region r, int version, int camX, int camZ, int exclude) {
        r.version = version;
        r.camX = camX;
        r.camZ = camZ;
        r.exclude = exclude;
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 16)) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int quads = LodMesher.build(store, LodStore.keyX(key), LodStore.keyZ(key), camX, camZ, exclude,
                    (x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, argb) -> {
                        builder.addVertex(x0, y0, z0).setColor(argb);
                        builder.addVertex(x1, y1, z1).setColor(argb);
                        builder.addVertex(x2, y2, z2).setColor(argb);
                        builder.addVertex(x3, y3, z3).setColor(argb);
                    });
            if (quads == 0) {
                if (r.buffer != null) {
                    r.buffer.close();
                    r.buffer = null;
                }
                return;
            }
            MeshData mesh = builder.buildOrThrow();
            if (r.buffer == null) {
                r.buffer = new VertexBuffer(BufferUsage.STATIC_WRITE);
            }
            r.buffer.bind();
            r.buffer.upload(mesh);
            VertexBuffer.unbind();
        }
    }

    /** Освобождает буферы (LOD выключен, другой мир). */
    public static void release() {
        for (Region r : REGIONS.values()) {
            if (r.buffer != null) {
                r.buffer.close();
            }
        }
        REGIONS.clear();
        current = null;
    }
}

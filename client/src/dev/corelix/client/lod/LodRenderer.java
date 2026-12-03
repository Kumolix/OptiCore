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
    }

    private static final Map<Long, Region> REGIONS = new HashMap<>();
    private static LodStore current;

    private LodRenderer() {}

    public static void render(double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
        if (!LodClient.active()) {
            release();
            return;
        }
        LodStore store = LodStore.of(LodClient.OVERWORLD);
        if (store != current) {
            release();
            current = store;
        }
        Minecraft mc = Minecraft.getInstance();
        int camChunkX = Math.floorDiv((int) Math.floor(camX), 16);
        int camChunkZ = Math.floorDiv((int) Math.floor(camZ), 16);
        int real = LodClient.real(mc.options.getEffectiveRenderDistance());

        // пересборка изменившихся регионов
        int built = 0;
        for (Long key : store.regionKeys()) {
            Region r = REGIONS.computeIfAbsent(key, k -> new Region());
            int v = store.version(key);
            if (r.version != v && built < BUILDS_PER_FRAME) {
                rebuild(store, key, r, v);
                built++;
            }
        }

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
                Matrix4f m = new Matrix4f(modelView).translate(
                        (float) (rx * REGION_BLOCKS - camX), (float) -camY, (float) (rz * REGION_BLOCKS - camZ));
                r.buffer.bind();
                r.buffer.drawWithShader(m, projection, shader);
            }
            VertexBuffer.unbind();
        }
        RenderSystem.enableCull();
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

    private static void rebuild(LodStore store, long key, Region r, int version) {
        r.version = version;
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 16)) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int quads = LodMesher.build(store, LodStore.keyX(key), LodStore.keyZ(key),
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

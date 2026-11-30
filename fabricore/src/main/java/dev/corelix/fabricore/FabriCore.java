package dev.corelix.fabricore;

import dev.corelix.api.CorelixMod;
import dev.corelix.api.ModContext;

import java.nio.file.Path;
import java.util.List;

/**
 * FabriCore API: запуск Fabric-модов поверх Corelix. Сейчас реализован этап 1 (поиск и разбор fabric.mod.json);
 * ремап Intermediary и запуск модов появятся в следующих этапах. План в docs/FABRICORE.md.
 */
public final class FabriCore implements CorelixMod {
    private static volatile List<FabricModManifest> mods = List.of();

    @Override
    public void onInit(ModContext ctx) {
        // основная папка mods игрока (её заполняют лаунчеры, мы туда ничего не пишем и ничего не удаляем)
        // и отдельная fabric-mods, которую мы создаём сами
        Path gameDir = ctx.gameDir();
        try {
            java.nio.file.Files.createDirectories(gameDir.resolve("fabric-mods"));
        } catch (java.io.IOException e) {
            ctx.warn("cannot create fabric-mods folder: " + e);
        }
        List<FabricModManifest> all = new java.util.ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String folder : new String[] {"mods", "fabric-mods"}) {
            FabricDiscovery.Result r = FabricDiscovery.scan(gameDir.resolve(folder));
            for (String p : r.problems()) {
                if (!p.contains("no fabric.mod.json")) { // чужие и кореликсовские jar в mods не проблема
                    ctx.warn(folder + ": " + p);
                }
            }
            for (FabricModManifest m : r.mods()) {
                if (ids.add(m.id())) {
                    all.add(m);
                }
            }
        }
        mods = List.copyOf(all);
        ctx.info("FabriCore: " + mods.size() + " Fabric mods found (mods, fabric-mods)");
        FabricRuntime.load(ctx, mods);
    }

    public static List<FabricModManifest> mods() {
        return mods;
    }
}

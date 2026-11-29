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
        Path dir = ctx.gameDir().resolve("fabric-mods");
        FabricDiscovery.Result r = FabricDiscovery.scan(dir);
        mods = r.mods();
        for (String p : r.problems()) {
            ctx.warn("fabric-mods: " + p);
        }
        for (FabricModManifest m : mods) {
            ctx.info("found Fabric mod " + m.id() + " " + m.version() + " (not started yet, needs Intermediary remap)");
        }
        ctx.info("FabriCore: " + mods.size() + " Fabric mods found in " + dir);
    }

    public static List<FabricModManifest> mods() {
        return mods;
    }
}

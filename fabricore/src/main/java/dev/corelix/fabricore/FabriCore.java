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
        // основная папка mods игрока и отдельная fabric-mods; в mods Corelix сам пропускает не свои jar,
        // а здесь мы берём из неё те, где есть fabric.mod.json
        Path gameDir = ctx.gameDir();
        List<FabricModManifest> all = new java.util.ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String folder : new String[] {"mods", "fabric-mods"}) {
            Path dir = gameDir.resolve(folder);
            FabricDiscovery.Result r = FabricDiscovery.scan(dir);
            for (String p : r.problems()) {
                if (!p.contains("no fabric.mod.json")) { // чужие и кореликсовские jar в mods не проблема
                    ctx.warn(folder + ": " + p);
                }
            }
            for (FabricModManifest m : r.mods()) {
                if (ids.add(m.id())) {
                    all.add(m);
                    ctx.info("found Fabric mod " + m.id() + " " + m.version() + " in " + folder
                            + " (not started yet, needs Intermediary remap)");
                } else {
                    ctx.warn(folder + ": duplicate Fabric mod id '" + m.id() + "' skipped (" + m.path().getFileName() + ")");
                }
            }
        }
        mods = List.copyOf(all);
        ctx.info("FabriCore: " + mods.size() + " Fabric mods found (mods, fabric-mods)");
    }

    public static List<FabricModManifest> mods() {
        return mods;
    }
}

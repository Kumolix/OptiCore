package dev.corelix.fabricore;

import java.nio.file.Path;

/** Fabric-мод, подключённый к игре: манифест и jar в именах нашего клиента. */
public record LoadedMod(FabricModManifest manifest, Path remappedJar) {}

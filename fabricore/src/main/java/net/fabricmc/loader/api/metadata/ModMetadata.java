package net.fabricmc.loader.api.metadata;

import net.fabricmc.loader.api.Version;

/** Совместимость с Fabric: часть методов метаданных мода. */
public interface ModMetadata {
    String getId();

    Version getVersion();

    String getName();

    String getDescription();
}

package net.fabricmc.loader.api;

import net.fabricmc.loader.api.metadata.ModMetadata;

import java.nio.file.Path;

/** Совместимость с Fabric: контейнер загруженного мода. */
public interface ModContainer {
    ModMetadata getMetadata();

    /** Корень содержимого мода (файловая система jar). */
    Path getRootPath();
}

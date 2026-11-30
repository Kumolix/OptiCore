package net.fabricmc.loader.api;

import dev.corelix.fabricore.FabricLoaderImpl;
import net.fabricmc.api.EnvType;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Совместимость с Fabric: подмножество API загрузчика. Остальные методы могут появиться позже. */
public interface FabricLoader {
    static FabricLoader getInstance() {
        return FabricLoaderImpl.INSTANCE;
    }

    <T> List<T> getEntrypoints(String key, Class<T> type);

    boolean isModLoaded(String id);

    Collection<ModContainer> getAllMods();

    Optional<ModContainer> getModContainer(String id);

    Path getGameDir();

    Path getConfigDir();

    EnvType getEnvironmentType();

    boolean isDevelopmentEnvironment();
}

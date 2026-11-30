package dev.corelix.fabricore;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModMetadata;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Реализация подмножества FabricLoader поверх списка подключённых модов. */
public final class FabricLoaderImpl implements FabricLoader {
    public static final FabricLoaderImpl INSTANCE = new FabricLoaderImpl();

    private FabricLoaderImpl() {}

    @Override
    public <T> List<T> getEntrypoints(String key, Class<T> type) {
        return FabricEntrypoints.instances(key, type);
    }

    @Override
    public boolean isModLoaded(String id) {
        return FabricRuntime.find(id) != null;
    }

    @Override
    public Collection<ModContainer> getAllMods() {
        List<ModContainer> out = new ArrayList<>();
        for (LoadedMod m : FabricRuntime.mods()) {
            out.add(new Container(m));
        }
        return out;
    }

    @Override
    public Optional<ModContainer> getModContainer(String id) {
        LoadedMod m = FabricRuntime.find(id);
        return m == null ? Optional.empty() : Optional.of(new Container(m));
    }

    @Override
    public Path getGameDir() {
        return FabricRuntime.gameDir();
    }

    @Override
    public Path getConfigDir() {
        return FabricRuntime.gameDir().resolve("config");
    }

    @Override
    public EnvType getEnvironmentType() {
        return EnvType.CLIENT;
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return false;
    }

    private record Container(LoadedMod mod) implements ModContainer {
        @Override
        public ModMetadata getMetadata() {
            FabricModManifest m = mod.manifest();
            return new ModMetadata() {
                @Override
                public String getId() {
                    return m.id();
                }

                @Override
                public Version getVersion() {
                    return new Version() {
                        @Override
                        public String getFriendlyString() {
                            return m.version();
                        }

                        @Override
                        public int compareTo(Version o) {
                            return m.version().compareTo(o.getFriendlyString());
                        }
                    };
                }

                @Override
                public String getName() {
                    return m.name();
                }

                @Override
                public String getDescription() {
                    return "";
                }
            };
        }

        @Override
        public Path getRootPath() {
            try {
                URI uri = URI.create("jar:" + mod.remappedJar().toUri());
                FileSystem fs;
                try {
                    fs = FileSystems.newFileSystem(uri, Map.of());
                } catch (java.nio.file.FileSystemAlreadyExistsException e) {
                    fs = FileSystems.getFileSystem(uri);
                }
                return fs.getPath("/");
            } catch (IOException e) {
                throw new IllegalStateException("cannot open " + mod.remappedJar(), e);
            }
        }
    }
}

package net.fabricmc.loader.impl;

import dev.corelix.fabricore.FabricEntrypoints;
import dev.corelix.fabricore.FabricModManifest;
import dev.corelix.fabricore.FabricRuntime;
import dev.corelix.fabricore.LoadedMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.ObjectShare;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.ContactInformation;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.Person;

import java.io.File;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Реализация настоящего интерфейса FabricLoader (API берётся из fabric-loader при сборке).
 * Класс лежит в пакете, где его ищет FabricLoader.getInstance().
 */
public final class FabricLoaderImpl implements FabricLoader {
    public static final FabricLoaderImpl INSTANCE = new FabricLoaderImpl();

    private final ObjectShare share = new Share();
    private final MappingResolver resolver = new Resolver();

    private FabricLoaderImpl() {}

    @Override
    public <T> List<T> getEntrypoints(String key, Class<T> type) {
        return FabricEntrypoints.instances(key, type);
    }

    @Override
    public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
        List<EntrypointContainer<T>> out = new ArrayList<>();
        for (LoadedMod mod : FabricRuntime.mods()) {
            for (T t : FabricEntrypoints.instances(mod, key, type)) {
                out.add(new EntrypointContainer<T>() {
                    @Override
                    public T getEntrypoint() {
                        return t;
                    }

                    @Override
                    public ModContainer getProvider() {
                        return new Container(mod);
                    }

                    @Override
                    public String getDefinition() {
                        return t.getClass().getName();
                    }
                });
            }
        }
        return out;
    }

    @Override
    public <T> void invokeEntrypoints(String key, Class<T> type, Consumer<? super T> invoker) {
        for (T t : getEntrypoints(key, type)) {
            invoker.accept(t);
        }
    }

    @Override
    public ObjectShare getObjectShare() {
        return share;
    }

    @Override
    public MappingResolver getMappingResolver() {
        return resolver;
    }

    @Override
    public Optional<ModContainer> getModContainer(String id) {
        LoadedMod m = FabricRuntime.find(id);
        return m == null ? Optional.empty() : Optional.of(new Container(m));
    }

    @Override
    public Collection<ModContainer> getAllMods() {
        List<ModContainer> out = new ArrayList<>();
        for (LoadedMod m : FabricRuntime.mods()) {
            out.add(new Container(m));
        }
        for (LoadedMod m : FabricRuntime.virtualMods()) {
            out.add(new Container(m));
        }
        return out;
    }

    @Override
    public boolean isModLoaded(String id) {
        return FabricRuntime.find(id) != null;
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return false;
    }

    @Override
    public EnvType getEnvironmentType() {
        return EnvType.CLIENT;
    }

    @Override
    public Object getGameInstance() {
        return null;
    }

    @Override
    public Path getGameDir() {
        return FabricRuntime.gameDir();
    }

    @Override
    public File getGameDirectory() {
        return getGameDir().toFile();
    }

    @Override
    public Path getConfigDir() {
        return getGameDir().resolve("config");
    }

    @Override
    public File getConfigDirectory() {
        return getConfigDir().toFile();
    }

    @Override
    public String[] getLaunchArguments(boolean sanitize) {
        return new String[0];
    }

    // ---- вспомогательные реализации ----

    private static final class Share implements ObjectShare {
        private final Map<String, Object> map = new ConcurrentHashMap<>();

        @Override
        public Object get(String key) {
            return map.get(key);
        }

        @Override
        public Object put(String key, Object value) {
            return map.put(key, value);
        }

        @Override
        public Object putIfAbsent(String key, Object value) {
            return map.putIfAbsent(key, value);
        }

        @Override
        public Object remove(String key) {
            return map.remove(key);
        }

        @Override
        public void whenAvailable(String key, BiConsumer<String, Object> consumer) {
            Object v = map.get(key);
            if (v != null) {
                consumer.accept(key, v);
            }
        }
    }

    /** Моды уже переведены в имена клиента; других пространств имён нет, поэтому имена возвращаются как есть. */
    private static final class Resolver implements MappingResolver {
        @Override
        public Collection<String> getNamespaces() {
            return List.of("named");
        }

        @Override
        public String getCurrentRuntimeNamespace() {
            return "named";
        }

        @Override
        public String mapClassName(String namespace, String className) {
            return className;
        }

        @Override
        public String unmapClassName(String targetNamespace, String className) {
            return className;
        }

        @Override
        public String mapFieldName(String namespace, String owner, String name, String descriptor) {
            return name;
        }

        @Override
        public String mapMethodName(String namespace, String owner, String name, String descriptor) {
            return name;
        }
    }

    private record Container(LoadedMod mod) implements ModContainer {
        @Override
        public ModMetadata getMetadata() {
            return new Meta(mod.manifest());
        }

        @Override
        public List<Path> getRootPaths() {
            return List.of(getRootPath());
        }

        @Override
        public ModOrigin getOrigin() {
            return new ModOrigin() {
                @Override
                public Kind getKind() {
                    return Kind.PATH;
                }

                @Override
                public List<Path> getPaths() {
                    return List.of(mod.remappedJar());
                }

                @Override
                public String getParentModId() {
                    return null;
                }

                @Override
                public String getParentSubLocation() {
                    return null;
                }
            };
        }

        @Override
        public Optional<ModContainer> getContainingMod() {
            return Optional.empty();
        }

        @Override
        public Collection<ModContainer> getContainedMods() {
            return List.of();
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

        @Override
        public Path getPath(String file) {
            Path root = getRootPath();
            return root.resolve(file.startsWith("/") ? file.substring(1) : file);
        }
    }

    private record Ver(String s) implements Version {
        @Override
        public String getFriendlyString() {
            return s;
        }

        @Override
        public int compareTo(Version o) {
            return s.compareTo(o.getFriendlyString());
        }

        @Override
        public String toString() {
            return s;
        }
    }

    private record Meta(FabricModManifest m) implements ModMetadata {
        @Override
        public String getType() {
            return "fabric";
        }

        @Override
        public String getId() {
            return m.id();
        }

        @Override
        public Collection<String> getProvides() {
            return m.provides();
        }

        @Override
        public Version getVersion() {
            return new Ver(m.version());
        }

        @Override
        public ModEnvironment getEnvironment() {
            return switch (m.environment()) {
                case "client" -> ModEnvironment.CLIENT;
                case "server" -> ModEnvironment.SERVER;
                default -> ModEnvironment.UNIVERSAL;
            };
        }

        @Override
        public Collection<ModDependency> getDependencies() {
            return List.of();
        }

        @Override
        public String getName() {
            return m.name();
        }

        @Override
        public String getDescription() {
            return "";
        }

        @Override
        public Collection<Person> getAuthors() {
            return List.of();
        }

        @Override
        public Collection<Person> getContributors() {
            return List.of();
        }

        @Override
        public ContactInformation getContact() {
            return ContactInformation.EMPTY;
        }

        @Override
        public Collection<String> getLicense() {
            return List.of();
        }

        @Override
        public Optional<String> getIconPath(int size) {
            return Optional.ofNullable(m.icon());
        }

        @Override
        public boolean containsCustomValue(String key) {
            return false;
        }

        @Override
        public CustomValue getCustomValue(String key) {
            return null;
        }

        @Override
        public Map<String, CustomValue> getCustomValues() {
            return Map.of();
        }

        @Override
        public boolean containsCustomElement(String key) {
            return false;
        }
    }
}

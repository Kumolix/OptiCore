package dev.corelix.fabricore;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Вызов точек входа Fabric-модов: "main", затем "client". Ошибка одного мода не мешает остальным и игре. */
public final class FabricEntrypoints {
    private static final AtomicBoolean RAN = new AtomicBoolean();

    private FabricEntrypoints() {}

    /** Вызывается из миксина в конце конструктора Minecraft. Повторные вызовы игнорируются. */
    public static void runClientSide() {
        if (!RAN.compareAndSet(false, true) || FabricRuntime.mods().isEmpty()) {
            return;
        }
        for (LoadedMod mod : FabricRuntime.mods()) {
            for (ModInitializer i : instances(mod, "main", ModInitializer.class)) {
                guard(mod, "main", i::onInitialize);
            }
        }
        for (LoadedMod mod : FabricRuntime.mods()) {
            for (ClientModInitializer i : instances(mod, "client", ClientModInitializer.class)) {
                guard(mod, "client", i::onInitializeClient);
            }
        }
    }

    public static <T> List<T> instances(String key, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (LoadedMod mod : FabricRuntime.mods()) {
            out.addAll(instances(mod, key, type));
        }
        return out;
    }

    public static <T> List<T> instances(LoadedMod mod, String key, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (String name : mod.manifest().entrypoints().getOrDefault(key, List.of())) {
            if (name.contains("::")) {
                FabricRuntime.warn(mod.manifest().id() + ": entrypoint '" + name + "' (method reference) is not supported yet");
                continue;
            }
            try {
                Class<?> cls = Class.forName(name, true, FabricEntrypoints.class.getClassLoader());
                if (!type.isAssignableFrom(cls)) {
                    FabricRuntime.warn(mod.manifest().id() + ": " + name + " does not implement " + type.getSimpleName());
                    continue;
                }
                out.add(type.cast(cls.getDeclaredConstructor().newInstance()));
            } catch (ReflectiveOperationException | LinkageError e) {
                FabricRuntime.warn(mod.manifest().id() + ": cannot create entrypoint " + name + " (" + e + ")");
            }
        }
        return out;
    }

    private static void guard(LoadedMod mod, String key, Runnable r) {
        try {
            r.run();
            FabricRuntime.info(mod.manifest().id() + ": " + key + " entrypoint done");
        } catch (Throwable t) {
            FabricRuntime.warn(mod.manifest().id() + ": " + key + " entrypoint failed: " + t);
            t.printStackTrace();
        }
    }
}

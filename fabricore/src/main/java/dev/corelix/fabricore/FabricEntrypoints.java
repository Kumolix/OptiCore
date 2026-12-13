package dev.corelix.fabricore;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Вызов точек входа Fabric-модов: "main", затем "client". Ошибка одного мода не мешает остальным и игре. */
public final class FabricEntrypoints {
    private static final AtomicBoolean MAIN_RAN = new AtomicBoolean();
    private static final AtomicBoolean CLIENT_RAN = new AtomicBoolean();

    private FabricEntrypoints() {}

    /**
     * Точки входа "main". Вызывается из миксина в BuiltInRegistries.bootStrap прямо перед заморозкой реестров, чтобы моды могли
     * регистрировать блоки, предметы и т.п. Если этот момент пропущен (миксин не применился), точки входа сработают позже
     * из {@link #runClientSide()}. Повторные вызовы игнорируются.
     */
    public static void runMain() {
        if (!MAIN_RAN.compareAndSet(false, true) || FabricRuntime.mods().isEmpty()) {
            return;
        }
        for (LoadedMod mod : FabricRuntime.mods()) {
            for (ModInitializer i : instances(mod, "main", ModInitializer.class)) {
                guard(mod, "main", i::onInitialize);
            }
        }
    }

    /** Вызывается из миксина в конце конструктора Minecraft: "main" (если ещё не было), затем "client". */
    public static void runClientSide() {
        runMain();
        if (!CLIENT_RAN.compareAndSet(false, true) || FabricRuntime.mods().isEmpty()) {
            return;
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
                T ref = methodReference(mod, name, type);
                if (ref != null) {
                    out.add(ref);
                }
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

    /** "pkg.Class::method": для интерфейса вызова без аргументов (ModInitializer и т.п.) создаём прокси на этот метод. */
    private static <T> T methodReference(LoadedMod mod, String ref, Class<T> type) {
        String id = mod.manifest().id();
        if (!type.isInterface()) {
            FabricRuntime.warn(id + ": entrypoint '" + ref + "' needs an interface type, got " + type.getName());
            return null;
        }
        int at = ref.indexOf("::");
        String cn = ref.substring(0, at);
        String mn = ref.substring(at + 2);
        try {
            Class<?> cls = Class.forName(cn, true, FabricEntrypoints.class.getClassLoader());
            java.lang.reflect.Method target = null;
            for (java.lang.reflect.Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals(mn) && m.getParameterCount() == 0) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                FabricRuntime.warn(id + ": no no-arg method for entrypoint '" + ref + "'");
                return null;
            }
            target.setAccessible(true);
            final java.lang.reflect.Method call = target;
            final Object instance = java.lang.reflect.Modifier.isStatic(call.getModifiers())
                    ? null
                    : cls.getDeclaredConstructor().newInstance();
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, args) -> {
                if (m.getDeclaringClass() == Object.class) {
                    return switch (m.getName()) {
                        case "toString" -> ref;
                        case "hashCode" -> System.identityHashCode(p);
                        default -> p == args[0];
                    };
                }
                try {
                    call.invoke(instance);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause();
                }
                return null;
            });
            return type.cast(proxy);
        } catch (ReflectiveOperationException | LinkageError e) {
            FabricRuntime.warn(id + ": cannot create entrypoint " + ref + " (" + e + ")");
            return null;
        }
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

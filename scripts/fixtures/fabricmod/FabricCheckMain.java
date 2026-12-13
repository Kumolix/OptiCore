import java.lang.reflect.Method;
import java.util.Arrays;

/** Запускается вместо игры: вызывает точки входа Fabric-модов и проверяет, что миксин FabriCore применён к Minecraft. */
public final class FabricCheckMain {
    public static void main(String[] args) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> minecraft = Class.forName("net.minecraft.client.Minecraft", false, loader);
        boolean patched = Arrays.stream(minecraft.getDeclaredMethods()).anyMatch(m -> m.getName().contains("corelix$fabricEntrypoints"));
        System.out.println("FABRIC_CHECK mixinPatched=" + patched);
        // как в настоящем запуске: Bootstrap заполняет реестры и замораживает их, "main" модов должен успеть до заморозки
        Class.forName("net.minecraft.SharedConstants", true, loader).getMethod("tryDetectVersion").invoke(null);
        Class.forName("net.minecraft.server.Bootstrap", true, loader).getMethod("bootStrap").invoke(null);
        Class<?> registries = Class.forName("net.minecraft.core.registries.BuiltInRegistries", true, loader);
        boolean hooked = Arrays.stream(registries.getDeclaredMethods()).anyMatch(m -> m.getName().contains("corelix$fabricEarlyMain"));
        Class<?> rl = Class.forName("net.minecraft.resources.ResourceLocation", true, loader);
        Object id = rl.getMethod("fromNamespaceAndPath", String.class, String.class).invoke(null, "probe", "early");
        Object stat = registries.getField("CUSTOM_STAT").get(null);
        Object registered = Class.forName("net.minecraft.core.Registry", true, loader).getMethod("containsKey", rl).invoke(stat, id);
        System.out.println("FABRIC_CHECK earlyHook=" + hooked + " registeredBeforeFreeze=" + registered);
        if (!hooked || !Boolean.TRUE.equals(registered)) {
            System.out.println("FABRIC_FAIL early main");
            System.exit(1);
        }
        Class<?> ep = Class.forName("dev.corelix.fabricore.FabricEntrypoints", true, loader);
        ep.getMethod("runClientSide").invoke(null);
        Class<?> loaderApi = Class.forName("net.fabricmc.loader.api.FabricLoader", true, loader);
        Object inst = loaderApi.getMethod("getInstance").invoke(null);
        Object loaded = loaderApi.getMethod("isModLoaded", String.class).invoke(inst, "probe");
        System.out.println("FABRIC_CHECK probeLoaded=" + loaded);
        if (!patched || !Boolean.TRUE.equals(loaded)) {
            System.out.println("FABRIC_FAIL");
            System.exit(1);
        }
        System.out.println("FABRIC_OK");
    }
}

import java.lang.reflect.Method;
import java.util.Arrays;

/** Запускается вместо игры: вызывает точки входа Fabric-модов и проверяет, что миксин FabriCore применён к Minecraft. */
public final class FabricCheckMain {
    public static void main(String[] args) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> minecraft = Class.forName("net.minecraft.client.Minecraft", false, loader);
        boolean patched = Arrays.stream(minecraft.getDeclaredMethods()).anyMatch(m -> m.getName().contains("corelix$fabricEntrypoints"));
        System.out.println("FABRIC_CHECK mixinPatched=" + patched);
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

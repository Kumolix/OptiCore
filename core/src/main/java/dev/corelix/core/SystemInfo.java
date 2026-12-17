package dev.corelix.core;

import dev.corelix.api.ModContext;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;

/** Диагностика окружения при старте: помогает понять, чем запуск отличается от ванильного. */
final class SystemInfo {
    private SystemInfo() {
    }

    static void log(ModContext ctx) {
        try {
            Runtime rt = Runtime.getRuntime();
            ctx.info("java=" + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
            ctx.info("jvm=" + System.getProperty("java.vm.name") + " / " + System.getProperty("java.vm.info"));
            ctx.info("os=" + System.getProperty("os.name") + " " + System.getProperty("os.arch")
                    + ", cores=" + rt.availableProcessors()
                    + ", maxHeap=" + (rt.maxMemory() >> 20) + " MB");
            StringBuilder gcs = new StringBuilder();
            for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                if (gcs.length() > 0) {
                    gcs.append(", ");
                }
                gcs.append(gc.getName());
            }
            ctx.info("gc=" + gcs);
            List<String> args = ManagementFactory.getRuntimeMXBean().getInputArguments();
            ctx.info("jvmArgs=" + args);
            String mode = System.getProperty("java.vm.info", "");
            if (mode.contains("interpreted")) {
                ctx.info("WARNING: JVM runs in interpreted-only mode (-Xint?) — FPS will be extremely low");
            }
            if (!args.isEmpty()) {
                for (String a : args) {
                    if (a.startsWith("-Xint") || a.startsWith("-XX:TieredStopAtLevel") || a.startsWith("-Xshare:off")
                            || a.startsWith("-XX:-UseCompressedOops") || a.contains("-javaagent")) {
                        ctx.info("note: unusual JVM arg " + a);
                    }
                }
            }
            ctx.info("gameDir=" + System.getProperty("user.dir"));
        } catch (Throwable t) {
            ctx.info("system info unavailable: " + t);
        }
    }
}

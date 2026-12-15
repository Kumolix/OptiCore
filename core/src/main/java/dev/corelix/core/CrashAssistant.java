package dev.corelix.core;

import dev.corelix.api.Corelix;
import dev.corelix.api.Mods;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Помощник при крахе: печатает в лог короткий разбор причины и пишет {@code crash-reports/corelix-last-crash.txt}
 * с этим разбором, версиями, списком модов и памятью. Нужен там, где системные папки недоступны: всё важное видно в логе.
 */
public final class CrashAssistant {
    private static volatile boolean enabled = true;
    private static volatile boolean handled;

    private CrashAssistant() {}

    static void configure(boolean on) {
        enabled = on;
    }

    /** Вызывается из хука краша игры. Никогда не бросает исключений наружу: краш и так идёт. */
    public static void onCrash(Path gameDir, Throwable crash, String title) {
        if (!enabled || handled) {
            return;
        }
        handled = true;
        try {
            List<String> analysis = CrashAnalyzer.analyze(crash, title);
            StringBuilder sb = new StringBuilder();
            sb.append("=== Corelix crash assistant ===\n");
            for (String l : analysis) {
                sb.append(l).append('\n');
            }
            Runtime rt = Runtime.getRuntime();
            sb.append("Corelix ").append(Corelix.version()).append(", java ").append(System.getProperty("java.version"))
                    .append(", heap ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append('/')
                    .append(rt.maxMemory() >> 20).append(" MB, cpus ").append(rt.availableProcessors()).append('\n');
            sb.append("Mods: ");
            for (Mods.Info m : Mods.loaded()) {
                sb.append(m.id()).append(' ').append(m.version()).append("; ");
            }
            sb.append('\n');
            String summary = sb.toString();
            System.out.println("[Corelix] " + summary.replace("\n", "\n[Corelix] "));
            if (gameDir != null) {
                Path dir = gameDir.resolve("crash-reports");
                Files.createDirectories(dir);
                StringWriter trace = new StringWriter();
                if (crash != null) {
                    crash.printStackTrace(new PrintWriter(trace));
                }
                Files.write(dir.resolve("corelix-last-crash.txt"),
                        (LocalDateTime.now() + "\n" + summary + "\n" + trace).getBytes(StandardCharsets.UTF_8));
                System.out.println("[Corelix] summary saved: crash-reports/corelix-last-crash.txt");
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[Corelix] crash assistant failed: " + e);
        }
    }
}

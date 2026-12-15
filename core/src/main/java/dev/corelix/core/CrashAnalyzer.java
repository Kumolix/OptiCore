package dev.corelix.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Разбор причины краша по цепочке исключений. Чистая логика без классов Minecraft. */
public final class CrashAnalyzer {
    private CrashAnalyzer() {}

    /** Короткий вывод: что случилось, вероятный виновник и что попробовать. */
    public static List<String> analyze(Throwable crash, String title) {
        List<String> out = new ArrayList<>();
        if (crash == null) {
            out.add("No exception attached to the crash report" + (title == null ? "" : " (" + title + ")"));
            return out;
        }
        Throwable root = crash;
        Set<Throwable> seen = new LinkedHashSet<>();
        while (root.getCause() != null && seen.add(root)) {
            root = root.getCause();
        }
        out.add("What: " + describe(crash) + (root != crash ? "  <- root cause: " + describe(root) : ""));
        if (title != null && !dev.corelix.api.Io.blank(title)) {
            out.add("Where: " + title);
        }

        Set<String> culprits = new LinkedHashSet<>();
        boolean mixin = false;
        boolean gl = false;
        for (Throwable t = crash; t != null; t = t.getCause()) {
            String n = t.getClass().getName();
            String m = String.valueOf(t.getMessage());
            if (n.startsWith("org.spongepowered.asm") || m.contains("Mixin apply") || m.contains("InvalidInjection")
                    || n.contains("MixinTransformerError")) {
                mixin = true;
            }
            if (m.contains("GLFW") || m.contains("OpenGL") || m.contains("GL_") || m.contains("EGL") || m.contains("ANGLE")) {
                gl = true;
            }
            for (StackTraceElement e : t.getStackTrace()) {
                String c = e.getClassName();
                if (c.startsWith("dev.corelix.client")) {
                    culprits.add("Corelix client part (" + shortName(c) + ")");
                } else if (c.startsWith("dev.corelix.core")) {
                    culprits.add("Corelix core (" + shortName(c) + ")");
                } else if (c.startsWith("dev.corelix.loader")) {
                    culprits.add("Corelix loader (" + shortName(c) + ")");
                }
            }
        }
        // чтобы не засорять: только первые два
        int shown = 0;
        for (String c : culprits) {
            if (shown++ >= 2) {
                break;
            }
            out.add("Suspect: " + c);
        }
        if (culprits.isEmpty() && !mixin) {
            out.add("Suspect: no Corelix frames in the stack, likely vanilla or a driver issue");
        }

        String rootMsg = String.valueOf(root.getMessage());
        if (root instanceof OutOfMemoryError || crash instanceof OutOfMemoryError) {
            if (rootMsg.contains("Metaspace")) {
                out.add("Hint: Metaspace is full. Raise -XX:MaxMetaspaceSize or the launcher memory setting.");
            } else if (rootMsg.contains("native thread")) {
                out.add("Hint: the system refused another thread. Lower worker.threads or close other apps.");
            } else if (rootMsg.contains("Direct buffer")) {
                out.add("Hint: native buffers ran out. Lower the render distance or mipmap levels.");
            } else {
                out.add("Hint: out of Java heap. Give the game more RAM or lower the render distance.");
            }
        }
        if (mixin) {
            out.add("Hint: a Mixin failed to apply. Remove the last added mod or update it for this Minecraft version.");
        }
        if (gl) {
            out.add("Hint: graphics driver or GL layer problem. Try another renderer or lower the render distance.");
        }
        return out;
    }

    private static String describe(Throwable t) {
        String m = t.getMessage();
        String name = t.getClass().getSimpleName();
        return m == null || dev.corelix.api.Io.blank(m) ? name : name + ": " + (m.length() > 200 ? m.substring(0, 200) + "..." : m);
    }

    private static String shortName(String cls) {
        int i = cls.lastIndexOf('.');
        return i < 0 ? cls : cls.substring(i + 1);
    }
}

package dev.corelix.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Определяет версию Minecraft: -Dcorelix.mc, иначе version.json внутри клиентского jar. */
final class McVersion {
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");

    private McVersion() {}

    static String detect(List<Path> classpath) {
        String prop = System.getProperty("corelix.mc");
        if (prop != null && !prop.trim().isEmpty()) {
            return prop.trim();
        }
        for (Path p : classpath) {
            if (!p.getFileName().toString().toLowerCase().endsWith(".jar")) {
                continue;
            }
            try (ZipFile zip = new ZipFile(p.toFile())) {
                if (zip.getEntry("net/minecraft/client/main/Main.class") == null) {
                    continue;
                }
                ZipEntry e = zip.getEntry("version.json");
                if (e == null) {
                    return null;
                }
                try (InputStream in = zip.getInputStream(e)) {
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                    }
                    Matcher m = ID.matcher(new String(out.toByteArray(), StandardCharsets.UTF_8));
                    return m.find() ? m.group(1) : null;
                }
            } catch (IOException ignored) {
                // не zip
            }
        }
        return null;
    }
}

package dev.corelix.fabricore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** Ищет Fabric-моды в отдельной папке (по умолчанию {@code <gameDir>/fabric-mods}). */
public final class FabricDiscovery {
    /** Найденные моды и проблемы по конкретным файлам. */
    public record Result(List<FabricModManifest> mods, List<String> problems) {}

    private FabricDiscovery() {}

    public static Result scan(Path dir) {
        List<FabricModManifest> mods = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return new Result(mods, problems);
        }
        List<Path> jars;
        try (Stream<Path> s = Files.list(dir)) {
            jars = s.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().toList();
        } catch (IOException e) {
            problems.add(dir + ": " + e);
            return new Result(mods, problems);
        }
        for (Path jar : jars) {
            String file = jar.getFileName().toString();
            try (JarFile jf = new JarFile(jar.toFile())) {
                JarEntry entry = jf.getJarEntry(FabricModManifest.FILE_NAME);
                if (entry == null) {
                    problems.add(file + ": no fabric.mod.json (not a Fabric mod)");
                    continue;
                }
                String json = new String(jf.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
                if (json.startsWith("\uFEFF")) {
                    json = json.substring(1);
                }
                mods.add(FabricModManifest.parse(json, jar));
            } catch (IllegalArgumentException | IOException e) {
                problems.add(file + ": " + e.getMessage());
            }
        }
        return new Result(mods, problems);
    }
}

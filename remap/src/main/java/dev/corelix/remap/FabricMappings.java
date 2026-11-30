package dev.corelix.remap;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Перевод имён Fabric (Intermediary) в имена, которые есть в нашем клиенте (Mojang, а где Mojang молчит, обфусцированные).
 * Берёт intermediary tiny v2 (official -> intermediary) и официальные маппинги Mojang (obf -> Mojang) и склеивает их
 * по общему обфусцированному имени. Имена членов Intermediary уникальны по всей игре (method_123, field_456),
 * поэтому члены ищутся по одному имени, без владельца и иерархии.
 */
final class FabricMappings {
    final Map<String, String> classes = new HashMap<>();
    final Map<String, String> methods = new HashMap<>();
    final Map<String, String> fields = new HashMap<>();

    private FabricMappings() {}

    static FabricMappings compose(Path tiny, MojangMappings moj) throws IOException {
        FabricMappings fm = new FabricMappings();
        try (BufferedReader r = Files.newBufferedReader(tiny, StandardCharsets.UTF_8)) {
            String header = r.readLine();
            if (header == null || !header.startsWith("tiny\t2\t")) {
                throw new IOException("expected tiny v2 mappings, got: " + header);
            }
            String obfClass = null;
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                if (line.charAt(0) == 'c') {
                    String[] p = line.split("\t");
                    if (p.length < 3) {
                        obfClass = null;
                        continue;
                    }
                    obfClass = p[1];
                    String finalName = moj.obfToMoj.getOrDefault(obfClass, obfClass);
                    if (!p[2].equals(finalName)) {
                        fm.classes.put(p[2], finalName);
                    }
                } else if (obfClass != null && line.startsWith("\tm\t")) {
                    String[] p = line.split("\t"); // "", m, desc, official, intermediary
                    if (p.length < 5 || p[3].charAt(0) == '<') {
                        continue;
                    }
                    Map<String, String> own = moj.methods.get(obfClass);
                    String named = own == null ? null : own.get(p[3] + p[2]);
                    String finalName = named != null ? named : p[3];
                    if (!p[4].equals(finalName)) {
                        fm.methods.put(p[4], finalName);
                    }
                } else if (obfClass != null && line.startsWith("\tf\t")) {
                    String[] p = line.split("\t");
                    if (p.length < 5) {
                        continue;
                    }
                    Map<String, String> own = moj.fields.get(obfClass);
                    String named = own == null ? null : own.get(p[3] + ":" + p[2]);
                    String finalName = named != null ? named : p[3];
                    if (!p[4].equals(finalName)) {
                        fm.fields.put(p[4], finalName);
                    }
                }
            }
        }
        return fm;
    }
}

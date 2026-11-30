package dev.corelix.remap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Переписывает Fabric-мод из имён Intermediary в имена нашего клиента: байткод классов и текстовые
 * файлы с именами игры (refmap Mixin, access widener, конфиги Mixin).
 */
public final class FabricModRemapper {
    private static final Pattern CLASS = Pattern.compile("net[/.]minecraft[/.]class_\\d+(?:\\$class_\\d+)*");
    private static final Pattern METHOD = Pattern.compile("method_\\d+");
    private static final Pattern FIELD = Pattern.compile("field_\\d+");

    private final FabricMappings maps;
    private final Remapper remapper;

    private FabricModRemapper(FabricMappings maps) {
        this.maps = maps;
        this.remapper = new Remapper() {
            @Override
            public String map(String internalName) {
                String r = maps.classes.get(internalName);
                return r != null ? r : internalName;
            }

            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                if (name.startsWith("method_")) {
                    String r = maps.methods.get(name);
                    return r != null ? r : name;
                }
                return name;
            }

            @Override
            public String mapFieldName(String owner, String name, String descriptor) {
                if (name.startsWith("field_")) {
                    String r = maps.fields.get(name);
                    return r != null ? r : name;
                }
                return name;
            }
        };
    }

    public static FabricModRemapper create(Path tinyV2, Path mojangClientTxt) throws IOException {
        return new FabricModRemapper(FabricMappings.compose(tinyV2, MojangMappings.parse(mojangClientTxt)));
    }

    /** Для проверок: во что превращается имя класса, метода и поля Intermediary (или само имя, если его нет). */
    public String mapClass(String intermediary) {
        return maps.classes.getOrDefault(intermediary, intermediary);
    }

    public String mapMethod(String intermediary) {
        return maps.methods.getOrDefault(intermediary, intermediary);
    }

    public String mapField(String intermediary) {
        return maps.fields.getOrDefault(intermediary, intermediary);
    }

    public int classCount() {
        return maps.classes.size();
    }

    public int methodCount() {
        return maps.methods.size();
    }

    public int fieldCount() {
        return maps.fields.size();
    }

    /** Переписывает jar мода. Подписи (META-INF/*.SF и т.п.) выбрасываются: после правки они недействительны. */
    public void remapJar(Path in, Path out) throws IOException {
        try (ZipFile zip = new ZipFile(in.toFile());
                OutputStream os = Files.newOutputStream(out);
                ZipOutputStream zos = new ZipOutputStream(os)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName();
                if (e.isDirectory() || name.startsWith("META-INF/") && (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA"))) {
                    continue;
                }
                byte[] data;
                try (InputStream is = zip.getInputStream(e)) {
                    data = is.readAllBytes();
                }
                if (name.endsWith(".class")) {
                    data = remapClass(data);
                } else if (name.endsWith(".refmap.json") || name.endsWith(".accesswidener") || name.endsWith(".mixins.json")) {
                    data = remapText(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                ZipEntry ne = new ZipEntry(name);
                ne.setTime(0);
                zos.putNextEntry(ne);
                zos.write(data);
                zos.closeEntry();
            }
        }
    }

    byte[] remapClass(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassRemapper(cw, remapper), 0);
        return cw.toByteArray();
    }

    String remapText(String s) {
        s = replaceAll(CLASS, s, true);
        s = replaceAll(METHOD, s, false);
        return replaceAll(FIELD, s, false);
    }

    private String replaceAll(Pattern p, String s, boolean isClass) {
        Matcher m = p.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String found = m.group();
            String repl;
            if (isClass) {
                boolean dotted = found.indexOf('/') < 0;
                String internal = found.replace('.', '/');
                String mapped = maps.classes.get(internal);
                repl = mapped == null ? found : dotted ? mapped.replace('/', '.') : mapped;
            } else if (found.startsWith("method_")) {
                repl = maps.methods.getOrDefault(found, found);
            } else {
                repl = maps.fields.getOrDefault(found, found);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(repl));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}

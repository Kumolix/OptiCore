package dev.corelix.remap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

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
                return mapClassName(internalName);
            }

            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                if (name.startsWith("method_")) {
                    String r = maps.methods.get(name);
                    return r != null ? r : name;
                }
                if (name.startsWith("comp_")) {
                    // доступ к компоненту record: метод называется как компонент
                    String r = maps.methods.get(name);
                    if (r == null) {
                        r = maps.fields.get(name);
                    }
                    return r != null ? r : name;
                }
                return name;
            }

            @Override
            public String mapFieldName(String owner, String name, String descriptor) {
                if (name.startsWith("field_") || name.startsWith("comp_")) {
                    String r = maps.fields.get(name);
                    return r != null ? r : name;
                }
                return name;
            }
        };
    }

    /** Вложенный класс без своей записи (например анонимный $1) получает имя внешнего класса в новых именах плюс суффикс. */
    private String mapClassName(String name) {
        String r = maps.classes.get(name);
        if (r != null) {
            return r;
        }
        int d = name.lastIndexOf('$');
        if (d > 0 && name.startsWith("net/minecraft/")) {
            String outer = mapClassName(name.substring(0, d));
            if (!outer.equals(name.substring(0, d))) {
                return outer + name.substring(d);
            }
        }
        return name;
    }

    public static FabricModRemapper create(Path tinyV2, Path mojangClientTxt) throws IOException {
        return new FabricModRemapper(FabricMappings.compose(tinyV2, MojangMappings.parse(mojangClientTxt)));
    }

    /** Для проверок: во что превращается имя класса, метода и поля Intermediary (или само имя, если его нет). */
    public String mapClass(String intermediary) {
        return mapClassName(intermediary);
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
        remapJar(in, out, java.util.Collections.emptySet());
    }

    /**
     * То же, но конфиги Mixin из {@code mixinConfigs} становятся необязательными ("required": false): ошибка в одном миксине
     * чужого мода тогда пишется в лог, а не роняет игру.
     */
    public void remapJar(Path in, Path out, java.util.Set<String> mixinConfigs) throws IOException {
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
                    data = RIo.readAll(is);
                }
                if (name.endsWith(".class")) {
                    data = remapClass(data);
                } else if (isGameNameFile(name)) {
                    data = remapText(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                if (mixinConfigs.contains(name)) {
                    data = makeOptional(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                ZipEntry ne = new ZipEntry(name);
                ne.setTime(0);
                zos.putNextEntry(ne);
                zos.write(data);
                zos.closeEntry();
            }
        }
    }

    /** Текстовые файлы мода, где встречаются имена игры: refmap (Loom называет его *-refmap.json), конфиги Mixin, access widener. */
    private static boolean isGameNameFile(String name) {
        if (name.endsWith(".accesswidener")) {
            return true;
        }
        if (!name.endsWith(".json") || name.equals("fabric.mod.json") || name.startsWith("data/") || name.startsWith("assets/")) {
            return false;
        }
        return true;
    }

    private static final Pattern REQUIRED = Pattern.compile("\"required\"\\s*:\\s*true");

    static String makeOptional(String json) {
        if (REQUIRED.matcher(json).find()) {
            return REQUIRED.matcher(json).replaceFirst("\"required\": false");
        }
        if (!json.contains("\"required\"")) {
            int brace = json.indexOf('{');
            if (brace >= 0) {
                return json.substring(0, brace + 1) + "\"required\": false," + json.substring(brace + 1);
            }
        }
        return json;
    }

    byte[] remapClass(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassNode cn = new ClassNode();
        cr.accept(cn, 0);
        stripServerOnly(cn);
        remapMixinTargets(cn);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(new ClassRemapper(cw, remapper));
        return cw.toByteArray();
    }

    private static final String ENV = "Lnet/fabricmc/api/Environment;";
    private static final String ENV_ITF = "Lnet/fabricmc/api/EnvironmentInterface;";
    private static final String ENV_ITFS = "Lnet/fabricmc/api/EnvironmentInterfaces;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    /** Значение enum-поля {@code value} аннотации (например SERVER у @Environment) или null. */
    private static String envValue(AnnotationNode a) {
        if (a.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            Object v = a.values.get(i + 1);
            if ("value".equals(a.values.get(i)) && v instanceof String[] && ((String[]) v).length == 2) {
                return ((String[]) v)[1];
            }
        }
        return null;
    }

    private static boolean serverOnly(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(visible, invisible)) {
            if (list == null) {
                continue;
            }
            for (AnnotationNode a : list) {
                if (ENV.equals(a.desc) && "SERVER".equals(envValue(a))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Клиент: убираем методы и поля с {@code @Environment(SERVER)} и интерфейсы с {@code @EnvironmentInterface(SERVER)}, как это делает Fabric Loader. */
    static void stripServerOnly(ClassNode cn) {
        cn.methods.removeIf(m -> serverOnly(m.visibleAnnotations, m.invisibleAnnotations));
        cn.fields.removeIf(f -> serverOnly(f.visibleAnnotations, f.invisibleAnnotations));
        List<AnnotationNode> itfs = new ArrayList<>();
        for (List<AnnotationNode> list : java.util.Arrays.asList(cn.visibleAnnotations, cn.invisibleAnnotations)) {
            if (list == null) {
                continue;
            }
            for (AnnotationNode a : list) {
                if (ENV_ITF.equals(a.desc)) {
                    itfs.add(a);
                } else if (ENV_ITFS.equals(a.desc) && a.values != null) {
                    for (int i = 0; i + 1 < a.values.size(); i += 2) {
                        if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?>) {
                            for (Object o : (List<?>) a.values.get(i + 1)) {
                                if (o instanceof AnnotationNode) {
                                    itfs.add((AnnotationNode) o);
                                }
                            }
                        }
                    }
                }
            }
        }
        for (AnnotationNode a : itfs) {
            if (!"SERVER".equals(envValue(a)) || a.values == null) {
                continue;
            }
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("itf".equals(a.values.get(i)) && a.values.get(i + 1) instanceof org.objectweb.asm.Type) {
                    cn.interfaces.remove(((org.objectweb.asm.Type) a.values.get(i + 1)).getInternalName());
                    cn.signature = null; // общий вид с убранным интерфейсом уже не сходится
                }
            }
        }
    }

    /** {@code @Mixin(targets = "net.minecraft.class_123")}: строки с именами классов тоже переводятся (ClassRemapper их не трогает). */
    private void remapMixinTargets(ClassNode cn) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(cn.visibleAnnotations, cn.invisibleAnnotations)) {
            if (list == null) {
                continue;
            }
            for (AnnotationNode a : list) {
                if (!MIXIN.equals(a.desc) || a.values == null) {
                    continue;
                }
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if ("targets".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?>) {
                        List<Object> mapped = new ArrayList<>();
                        for (Object o : (List<?>) a.values.get(i + 1)) {
                            mapped.add(o instanceof String ? mapTargetName((String) o) : o);
                        }
                        a.values.set(i + 1, mapped);
                    }
                }
            }
        }
    }

    private String mapTargetName(String name) {
        boolean dotted = name.indexOf('/') < 0;
        String internal = name.replace('.', '/');
        String mapped = mapClassName(internal);
        return dotted ? mapped.replace('/', '.') : mapped;
    }

    String remapText(String s) {
        s = replaceAll(CLASS, s, true);
        s = replaceAll(METHOD, s, false);
        return replaceAll(FIELD, s, false);
    }

    private String replaceAll(Pattern p, String s, boolean isClass) {
        Matcher m = p.matcher(s);
        StringBuffer sb = new StringBuffer();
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

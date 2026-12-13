package dev.corelix.fabricore;

import dev.corelix.api.ClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Access wideners Fabric-модов: расширяют доступ к классам, методам и полям игры (public, снятие final) при загрузке класса.
 * Файлы уже переведены ремаппером в имена клиента. Поддержаны форматы v1 и v2, префикс {@code transitive-} игнорируется.
 */
public final class AccessWideners implements ClassTransformer {
    private enum Kind { ACCESSIBLE, EXTENDABLE, MUTABLE }

    private record Rule(Kind kind, String member, String name, String desc) {}

    private final Map<String, List<Rule>> byClass = new ConcurrentHashMap<>();

    /** Читает файл access widener. Возвращает число правил; ошибочные строки пропускаются. */
    public int load(String text) {
        int count = 0;
        boolean header = true;
        for (String raw : text.split("\\R")) {
            String line = raw;
            int hash = line.indexOf('#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] t = line.split("\\s+");
            if (header) {
                header = false;
                if (t[0].equals("accessWidener")) {
                    continue;
                }
            }
            String directive = t[0].startsWith("transitive-") ? t[0].substring("transitive-".length()) : t[0];
            Kind kind;
            switch (directive) {
                case "accessible": kind = Kind.ACCESSIBLE; break;
                case "extendable": kind = Kind.EXTENDABLE; break;
                case "mutable": kind = Kind.MUTABLE; break;
                default: continue;
            }
            if (t.length < 3) {
                continue;
            }
            String member = t[1];
            Rule rule;
            String owner = t[2];
            if (member.equals("class") && t.length == 3) {
                rule = new Rule(kind, "class", null, null);
            } else if ((member.equals("method") || member.equals("field")) && t.length >= 5) {
                rule = new Rule(kind, member, t[3], t[4]);
            } else {
                continue;
            }
            byClass.computeIfAbsent(owner, k -> new ArrayList<>()).add(rule);
            count++;
        }
        return count;
    }

    public boolean isEmpty() {
        return byClass.isEmpty();
    }

    @Override
    public byte[] transform(String className, byte[] classBytes) {
        List<Rule> rules = byClass.get(className.replace('.', '/'));
        if (rules == null) {
            return null;
        }
        ClassNode cn = new ClassNode();
        new ClassReader(classBytes).accept(cn, 0);
        apply(cn, rules);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        return cw.toByteArray();
    }

    static void apply(ClassNode cn, List<Rule> rules) {
        for (Rule r : rules) {
            switch (r.member()) {
                case "class":
                    cn.access = widen(cn.access, r.kind(), false);
                    for (InnerClassNode in : cn.innerClasses) {
                        if (in.name.equals(cn.name)) {
                            in.access = widen(in.access, r.kind(), false);
                        }
                    }
                    break;
                case "method":
                    for (MethodNode m : cn.methods) {
                        if (m.name.equals(r.name()) && m.desc.equals(r.desc())) {
                            m.access = widen(m.access, r.kind(), true);
                        }
                    }
                    break;
                default:
                    for (FieldNode f : cn.fields) {
                        if (f.name.equals(r.name()) && f.desc.equals(r.desc())) {
                            f.access = r.kind() == Kind.MUTABLE ? f.access & ~Opcodes.ACC_FINAL
                                    : widen(f.access, r.kind(), false);
                        }
                    }
            }
        }
    }

    private static int widen(int access, Kind kind, boolean method) {
        switch (kind) {
            case ACCESSIBLE:
                return (access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
            case EXTENDABLE:
                if (method) {
                    // метод: protected (если не public) и не final; класс: public и не final
                    int a = access & ~Opcodes.ACC_FINAL;
                    if ((a & Opcodes.ACC_PUBLIC) == 0) {
                        a = (a & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PROTECTED;
                    }
                    return a;
                }
                return ((access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC) & ~Opcodes.ACC_FINAL;
            default:
                return access & ~Opcodes.ACC_FINAL;
        }
    }

    /** Для проверок: прогоняет правила и возвращает права доступа члена после правки (или -1, если члена нет). */
    static Map<String, Integer> demo(byte[] classBytes, String text) {
        AccessWideners aw = new AccessWideners();
        aw.load(text);
        ClassNode cn = new ClassNode();
        new ClassReader(classBytes).accept(cn, 0);
        aw.apply(cn, aw.byClass.getOrDefault(cn.name, List.of()));
        Map<String, Integer> out = new HashMap<>();
        out.put("class", cn.access);
        for (MethodNode m : cn.methods) {
            out.put(m.name + m.desc, m.access);
        }
        for (FieldNode f : cn.fields) {
            out.put(f.name + ":" + f.desc, f.access);
        }
        return out;
    }
}

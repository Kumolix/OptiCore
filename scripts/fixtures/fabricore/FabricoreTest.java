package dev.corelix.fabricore;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;
import java.util.Map;

/** Проверки access widener и вырезания @Environment(SERVER) без игры. */
public final class FabricoreTest {
    private static int fails;

    private static void check(boolean ok, String name) {
        System.out.println((ok ? "ok   " : "FAIL ") + name);
        if (!ok) {
            fails++;
        }
    }

    private static byte[] sample() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V21, Opcodes.ACC_FINAL, "a/B", null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "x", "I", null, null).visitEnd();
        cw.visitMethod(Opcodes.ACC_PRIVATE, "foo", "()V", null, null).visitEnd();
        cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, "bar", "()V", null, null).visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    public static void main(String[] args) {
        String aw = "accessWidener v2 named\n# комментарий\n"
                + "accessible class a/B\nextendable class a/B\n"
                + "accessible field a/B x I\nmutable field a/B x I\n"
                + "accessible method a/B foo ()V\nextendable method a/B bar ()V\n"
                + "transitive-accessible method a/B nothere ()V\n";
        Map<String, Integer> r = AccessWideners.demo(sample(), aw);
        check((r.get("class") & Opcodes.ACC_PUBLIC) != 0 && (r.get("class") & Opcodes.ACC_FINAL) == 0, "class public and not final");
        int x = r.get("x:I");
        check((x & Opcodes.ACC_PUBLIC) != 0 && (x & (Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) == 0, "field public and mutable");
        int foo = r.get("foo()V");
        check((foo & Opcodes.ACC_PUBLIC) != 0 && (foo & Opcodes.ACC_PRIVATE) == 0, "private method becomes public");
        int bar = r.get("bar()V");
        check((bar & Opcodes.ACC_FINAL) == 0, "final method becomes extendable");

        AccessWideners w = new AccessWideners();
        check(w.load(aw) == 7, "seven rules parsed");
        check(w.transform("other.Class", new byte[0]) == null, "other classes untouched");

        ClassNode cn = new ClassNode();
        new ClassReader(sample()).accept(cn, 0);
        MethodNode srv = new MethodNode(Opcodes.ACC_PUBLIC, "onlyServer", "()V", null, null);
        AnnotationNode a = new AnnotationNode("Lnet/fabricmc/api/Environment;");
        a.values = List.of("value", new String[] {"Lnet/fabricmc/api/EnvType;", "SERVER"});
        srv.visibleAnnotations = List.of(a);
        MethodNode cli = new MethodNode(Opcodes.ACC_PUBLIC, "onlyClient", "()V", null, null);
        AnnotationNode c = new AnnotationNode("Lnet/fabricmc/api/Environment;");
        c.values = List.of("value", new String[] {"Lnet/fabricmc/api/EnvType;", "CLIENT"});
        cli.visibleAnnotations = List.of(c);
        cn.methods.add(srv);
        cn.methods.add(cli);
        FieldNode f = new FieldNode(Opcodes.ACC_PUBLIC, "srvField", "I", null, null);
        f.visibleAnnotations = List.of(a);
        cn.fields.add(f);
        dev.corelix.remap.FabricModRemapperTestAccess.strip(cn);
        boolean hasSrv = cn.methods.stream().anyMatch(m -> m.name.equals("onlyServer"));
        boolean hasCli = cn.methods.stream().anyMatch(m -> m.name.equals("onlyClient"));
        check(!hasSrv && hasCli, "SERVER method removed, CLIENT kept");
        check(cn.fields.stream().noneMatch(fl -> fl.name.equals("srvField")), "SERVER field removed");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("fabricore tests passed");
    }
}

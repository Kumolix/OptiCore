package dev.corelix.remap;

import java.nio.file.Path;

/** Командная строка для CI и отладки: ремап и проверка результата. */
public final class Cli {
    private Cli() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 4 && args[0].equals("remap")) {
            ClientRemapper.remapTo(java.nio.file.Paths.get(args[1]), java.nio.file.Paths.get(args[2]), java.nio.file.Paths.get(args[3]));
        } else if (args.length == 3 && args[0].equals("verify")) {
            System.exit(Verify.run(java.nio.file.Paths.get(args[1]), java.nio.file.Paths.get(args[2])));
        } else if (args.length == 5 && args[0].equals("remap-fabric")) {
            FabricModRemapper.create(java.nio.file.Paths.get(args[2]), java.nio.file.Paths.get(args[1])).remapJar(java.nio.file.Paths.get(args[3]), java.nio.file.Paths.get(args[4]));
        } else if (args.length == 3 && args[0].equals("verify-fabric")) {
            System.exit(verifyFabric(java.nio.file.Paths.get(args[1]), java.nio.file.Paths.get(args[2])));
        } else {
            System.err.println("usage:\n  remap <client.jar> <client.txt> <out.jar>\n  verify <remapped.jar> <libs-dir>\n  remap-fabric <client.txt> <intermediary.tiny> <mod.jar> <out.jar>\n  verify-fabric <client.txt> <intermediary.tiny>");
            System.exit(2);
        }
    }

    /** Проверка на настоящих маппингах: известные имена Intermediary должны превращаться в ожидаемые имена Mojang. */
    private static int verifyFabric(Path clientTxt, Path tiny) throws Exception {
        FabricModRemapper r = FabricModRemapper.create(tiny, clientTxt);
        System.out.println("composed: classes " + r.classCount() + ", methods " + r.methodCount() + ", fields " + r.fieldCount());
        int bad = 0;
        String c = r.mapClass("net/minecraft/class_310");
        System.out.println("class_310 -> " + c);
        if (!c.equals("net/minecraft/client/Minecraft")) {
            bad++;
        }
        String m = r.mapMethod("method_1551");
        System.out.println("method_1551 -> " + m);
        if (!m.equals("getInstance")) {
            bad++;
        }
        if (r.classCount() < 5000 || r.methodCount() < 10000) {
            System.out.println("too few mappings composed");
            bad++;
        }
        bad += bytecodeCheck(r);
        System.out.println(bad == 0 ? "OK" : "FAILED");
        return bad == 0 ? 0 : 1;
    }

    /** Собирает класс, вызывающий class_310.method_1551(), перегоняет и читает обратно. */
    private static int bytecodeCheck(FabricModRemapper r) {
        org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        cw.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_PUBLIC, "test/Probe", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor mv = cw.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                "run", "()Lnet/minecraft/class_310;", null, null);
        mv.visitCode();
        mv.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "net/minecraft/class_310", "method_1551",
                "()Lnet/minecraft/class_310;", false);
        mv.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        byte[] out = r.remapClass(cw.toByteArray());
        final String[] seen = new String[1];
        new org.objectweb.asm.ClassReader(out).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int a, String n, String d, String sig, String[] ex) {
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                        seen[0] = owner + "." + name + desc;
                    }
                };
            }
        }, 0);
        System.out.println("bytecode: " + seen[0]);
        boolean ok = "net/minecraft/client/Minecraft.getInstance()Lnet/minecraft/client/Minecraft;".equals(seen[0]);
        return ok ? 0 : 1;
    }
}

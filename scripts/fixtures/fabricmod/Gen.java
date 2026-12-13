import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** Собирает тестовый «Fabric-мод» в именах Intermediary: main-точка входа, которая печатает имя класса class_310 после перевода. */
public final class Gen {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "test/FabricProbe", null, "java/lang/Object",
                new String[] {"net/fabricmc/api/ModInitializer"});
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "onInitialize", "()V", null, null);
        mv.visitCode();
        mv.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        mv.visitLdcInsn(Type.getObjectType("net/minecraft/class_310")); // после перевода: Minecraft
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/String;)V", false);
        // регистрация записи в реестре CUSTOM_STAT: сработает, только если main вызван до заморозки реестров
        mv.visitLdcInsn("probe");
        mv.visitLdcInsn("early");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/resources/ResourceLocation", "fromNamespaceAndPath",
                "(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;", false);
        mv.visitVarInsn(Opcodes.ASTORE, 1);
        mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/core/registries/BuiltInRegistries", "CUSTOM_STAT",
                "Lnet/minecraft/core/Registry;");
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/core/Registry", "register",
                "(Lnet/minecraft/core/Registry;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/Object;)Ljava/lang/Object;", true);
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();

        String json = "{\"schemaVersion\":1,\"id\":\"probe\",\"version\":\"1.0.0\",\"name\":\"Probe\",\"environment\":\"client\","
                + "\"entrypoints\":{\"main\":[\"test.FabricProbe\"]},\"depends\":{\"fabricloader\":\">=0.15\",\"minecraft\":\"*\"}}";
        try (OutputStream os = Files.newOutputStream(Path.of(args[0])); JarOutputStream jos = new JarOutputStream(os)) {
            jos.putNextEntry(new JarEntry("fabric.mod.json"));
            jos.write(json.getBytes(StandardCharsets.UTF_8));
            jos.closeEntry();
            jos.putNextEntry(new JarEntry("test/FabricProbe.class"));
            jos.write(cw.toByteArray());
            jos.closeEntry();
        }
    }
}

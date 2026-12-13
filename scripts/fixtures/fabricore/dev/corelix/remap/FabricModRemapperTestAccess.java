package dev.corelix.remap;

import org.objectweb.asm.tree.ClassNode;

/** Мост к пакетно-закрытому методу для проверки. */
public final class FabricModRemapperTestAccess {
    private FabricModRemapperTestAccess() {}

    public static void strip(ClassNode cn) {
        FabricModRemapper.stripServerOnly(cn);
    }
}

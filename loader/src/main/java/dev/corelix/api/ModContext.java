package dev.corelix.api;

import java.nio.file.Path;

/** Всё, что загрузчик даёт моду. Намеренно узкий API. */
public interface ModContext {
    String modId();

    Path gameDir();

    /** Папка {@code <gameDir>/config}. */
    Path configDir();

    Platform platform();

    /** Регистрирует трансформер байткода. Вызывать из {@link CorelixMod#onInit}. */
    void registerTransformer(ClassTransformer transformer);

    /** Добавляет jar или папку в classpath загрузчика (для модов, которые приносят свои классы, например Fabric-моды). */
    void addToClasspath(Path path);

    /** Регистрирует ещё один конфиг Mixin (имя файла внутри jar на classpath). Вызывать из {@link CorelixMod#onInit}. */
    void registerMixinConfig(String config);

    void info(String message);

    void warn(String message);
}

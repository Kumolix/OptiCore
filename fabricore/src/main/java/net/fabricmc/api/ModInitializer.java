package net.fabricmc.api;

/** Совместимость с Fabric: точка входа "main". */
@FunctionalInterface
public interface ModInitializer {
    void onInitialize();
}

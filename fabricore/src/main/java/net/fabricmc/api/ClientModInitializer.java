package net.fabricmc.api;

/** Совместимость с Fabric: точка входа "client". */
@FunctionalInterface
public interface ClientModInitializer {
    void onInitializeClient();
}

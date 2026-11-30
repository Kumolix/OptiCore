package net.fabricmc.api;

/** Совместимость с Fabric: точка входа "server" (в клиенте Corelix не вызывается). */
@FunctionalInterface
public interface DedicatedServerModInitializer {
    void onInitializeServer();
}

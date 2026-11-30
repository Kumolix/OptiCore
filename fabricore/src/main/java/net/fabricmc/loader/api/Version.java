package net.fabricmc.loader.api;

/** Совместимость с Fabric: версия мода (только строковое представление). */
public interface Version extends Comparable<Version> {
    String getFriendlyString();
}

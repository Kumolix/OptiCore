# FabriCore API (план, не начато)

Статус: этап 1 готов; этап 2 (перевод Intermediary в Mojang, `FabricModRemapper`, проверка в CI) в работе (модуль `fabricore`: поиск и разбор `fabric.mod.json` в папках `mods` и `fabric-mods`, моды пока не запускаются).

Цель: запускать Fabric-моды поверх Corelix. Игроки на Fabric подключаются и так (сетевой протокол не меняется).

Этапы:
1. Таблица Intermediary → Mojang: ремап jar'ов Fabric-модов и их Mixin-рефмапов (ремаппер Corelix уже есть).
2. Разбор `fabric.mod.json`: id, версия, entrypoints (main/client), depends, mixins; подключение к загрузчику Corelix.
3. Подмножество API `net.fabricmc.loader.api.FabricLoader` (список модов, пути, окружение, entrypoints).
4. Запуск настоящего Fabric API (Apache-2.0) как обычного мода поверх этого слоя.
5. Совместимость: моды, дублирующие встроенные оптимизации Corelix, отключаются или подменяются (двойной Mixin на одни методы ломает игру).

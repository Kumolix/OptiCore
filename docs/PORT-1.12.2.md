# Порт на Minecraft 1.12.2 (ветка mc/1.12.2)

Семейства версий живут в ветках `mc/<версия>`; общий код (ядро, загрузчик, установщик) переносится из `main` слиянием.

## Что отличается от 1.21.3
- Запуск: `net.minecraft.launchwrapper.Launch` с твикером, а не `net.minecraft.client.main.Main`. Нужен твикер Corelix (`--tweakClass`) вместо подмены `mainClass`.
- Имена: официальных маппингов Mojang для 1.12.2 нет. Нужны Intermediary 1.12.2 (есть у Fabric) и имена MCP или Legacy Yarn для написания миксинов.
- Mixin: sponge-mixin 0.7.x для LaunchWrapper, рефмапы нужны обязательно.
- Java 8 (на Android обычно 8 или 17 с совместимостью). Код ядра на Java 21 придётся собирать с `--release 8`.
- Рендер: фиксированный конвейер OpenGL 1.x/2.x и VBO вместо шейдеров 1.17+. LOD придётся рисовать другим способом.
- Генерация мира: нет `ChunkGenerator.getBaseHeight`. LOD сервером не досэмплируется, источник только посещённые клиентом чанки (плюс запись на диск).

## План
1. Твикер и загрузчик под LaunchWrapper, установщик с профилем (`mainClass = net.minecraft.launchwrapper.Launch`, `--tweakClass dev.corelix.tweak.CorelixTweaker`).
2. Проверка миксинов на настоящем клиенте 1.12.2 в CI (как `MixinCheckMain` для 1.21.3).
3. Переносимое: профайлер, настройка кучи, окклюзионный culling сущностей, пул потоков.
4. LOD из клиентских чанков + хранение на диске.
5. FabriCore для 1.12.2 не делается (там Forge-экосистема, а не Fabric).

## Результаты разведки CI (16.12.2026, workflow probe-1122 на main)

- Версия JSON 1.12.2: `mainClass = net.minecraft.client.main.Main` (не LaunchWrapper), аргументы в `minecraftArguments`. Значит `CorelixMain` можно ставить как главный класс так же, как для современных версий; LaunchWrapper/Tweaker не нужны.
- В `downloads` только `client` и `server`: официальных маппингов Mojang (`client_mappings`) нет.
- Названия: Fabric-intermediary для 1.12.2 на maven.fabricmc.net нет (404). Есть Legacy Fabric: `net.legacyfabric:yarn:1.12.2+build.383` на maven.legacyfabric.net (в нём `mappings/mappings.tiny`, intermediary и named); intermediary Legacy Fabric лежит рядом (`net.legacyfabric:intermediary`), его путь надо уточнить в следующей разведке.
- Клиент: LWJGL 2.9.x, Java 8; Mixin 0.8.x и ASM 9 из mixin-support на Java 8 запускаются.

План базы: (1) разбор tiny в `remap` (official -> intermediary -> named) и режим `ClientRemapper` с ним; (2) скачивание маппингов в установщике; (3) отдельный мод `client-1.12` с Mob AI и профилировщиком на именах Legacy Yarn; (4) проверка Mixin в CI на настоящем клиенте.

#!/usr/bin/env bash
# Проверка универсального бандла без Minecraft: поддельный клиентский jar (Main + version.json) и запуск загрузчика.
# Загрузчик обязан определить версию по version.json и подхватить clients/<версия> рядом с mods.
# Использование: scripts/test-bundle.sh <corelix-bundle.zip> <версия> [другая версия]
set -uo pipefail
ZIP="$(realpath "$1")"; MC="$2"
T="$(mktemp -d)"
unzip -q "$ZIP" -d "$T/b"
unzip -l "$ZIP" | awk '{print $4}' | grep -E "clients/|mods/|VERSION|versions.txt" | head -60
mkdir -p "$T/src/net/minecraft/client/main" "$T/fake" "$T/g"
cat > "$T/src/net/minecraft/client/main/Main.java" <<'JAVA'
package net.minecraft.client.main;
public class Main { public static void main(String[] a) { System.out.println("FAKE_MAIN mc=" + System.getProperty("corelix.mc")); } }
JAVA
javac -d "$T/fake" "$T/src/net/minecraft/client/main/Main.java"
printf '{"id":"%s","name":"%s"}' "$MC" "$MC" > "$T/fake/version.json"
jar cf "$T/fake.jar" -C "$T/fake" .
OUT="$(java -Dcorelix.platform=desktop -Dcorelix.libs="$T/b/libs" -Dcorelix.mods="$T/b/mods" \
  -cp "$T/b/corelix-loader.jar:$T/fake.jar" dev.corelix.loader.CorelixMain --gameDir "$T/g" 2>&1)"
echo "$OUT" | head -30
grep -q "Minecraft $MC" <<<"$OUT" || { echo "ПРОВАЛ: версия не определена"; exit 1; }
grep -q "mod corelix-client" <<<"$OUT" || { echo "ПРОВАЛ: клиентский мод $MC не подхвачен"; exit 1; }
grep -q "no Corelix client mod" <<<"$OUT" && { echo "ПРОВАЛ: нет клиента для $MC"; exit 1; }
[ -f "$T/b/fabricore/corelix-fabricore.jar" ] || { echo "ПРОВАЛ: в бандле нет fabricore/"; exit 1; }
grep -q "corelix-fabricore" <<<"$OUT" && { echo "ПРОВАЛ: FabriCore загрузился без запроса"; exit 1; }
echo "бандл: версия $MC определена, клиентский мод подхвачен"

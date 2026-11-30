#!/usr/bin/env bash
# Полная цепочка FabriCore на НАСТОЯЩЕМ клиенте: тестовый Fabric-мод (имена Intermediary) лежит в основной папке mods,
# загрузчик переводит его в имена Mojang, подключает, применяет миксин FabriCore и вызывает точку входа.
# Нужна сеть, поэтому запускается в CI после: gradle build && gradle :mixin-support:bundle
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MC="$(grep '^minecraftVersion=' "$ROOT/gradle.properties" | cut -d= -f2)"
LOADER="$ROOT/loader/build/libs/corelix-loader.jar"
REMAP="$ROOT/remap/build/libs/corelix-remap.jar"
BUNDLE="$ROOT/mixin-support/build/bundle"
FIX="$ROOT/scripts/fixtures/fabricmod"
W="${CORELIX_VERIFY_DIR:-$(mktemp -d)}"
bash "$ROOT/scripts/fetch-client.sh" "$MC" "$W" >/dev/null
[ -f "$W/intermediary.tiny" ] || {
  curl -fsSL "https://maven.fabricmc.net/net/fabricmc/intermediary/$MC/intermediary-$MC-v2.jar" -o "$W/intermediary.jar"
  python3 - "$W" <<'PY'
import sys, zipfile
w = sys.argv[1]
with zipfile.ZipFile(w + "/intermediary.jar") as z:
    open(w + "/intermediary.tiny", "wb").write(z.read("mappings/mappings.tiny"))
PY
}
MCLIBS="$(ls "$W"/libs/*.jar | tr '\n' ':')"

LIBS="$W/fabric-libs"; rm -rf "$LIBS"; mkdir -p "$LIBS"
cp "$BUNDLE"/*.jar "$REMAP" "$LIBS/"

B="$W/fabric-build"; rm -rf "$B"; mkdir -p "$B"
javac -nowarn -cp "$REMAP" -d "$B" "$FIX/Gen.java" "$FIX/FabricCheckMain.java"
G="$W/fabric-game"; rm -rf "$G"; mkdir -p "$G/mods" "$G/mappings"
java -cp "$B:$REMAP" Gen "$G/mods/probe-fabric-mod.jar"
cp "$W/intermediary.tiny" "$G/mappings/intermediary.tiny"
cp "$ROOT/core/build/libs/corelix-core.jar" "$ROOT/fabricore/build/libs/corelix-fabricore.jar" "$G/mods/"

echo "--- запуск через загрузчик"
set +e
OUT="$(java -Xmx2g -Dcorelix.platform=desktop -Dcorelix.libs="$LIBS" -Dcorelix.mappings="$W/client.txt" \
  -Dcorelix.cache="$W/fabric-cache" -Dcorelix.mainClass=FabricCheckMain \
  -cp "$LOADER:$B:$W/client.jar:$MCLIBS" dev.corelix.loader.CorelixMain --gameDir "$G" 2>&1)"
code=$?
set -e
echo "$OUT" | tail -40
if [ "$code" -ne 0 ] || ! grep -q "FABRIC_OK" <<<"$OUT" || ! grep -q "^net.minecraft.client.Minecraft$" <<<"$OUT"; then
  echo "ПРОВЕРКА FABRICORE НЕ ПРОЙДЕНА (код $code)"
  exit 1
fi
[ -d "$G/fabric-mods" ] || { echo "папка fabric-mods не создана"; exit 1; }
echo "FabriCore на настоящем клиенте $MC работает"

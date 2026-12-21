#!/usr/bin/env bash
# Проверка универсального установщика без сети: собирает его из фиктивного бандла, ставит в пустые папки и проверяет результат.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
T="$(mktemp -d)"
mkdir -p "$T/dist/mods" "$T/dist/libs" "$T/dist/clients/1.21.3" "$T/dist/clients/1.20.1" "$T/dist/fabricore" "$T/mc" "$T/mc2"
echo x > "$T/dist/corelix-loader.jar"; echo x > "$T/dist/mods/corelix-core.jar"; echo x > "$T/dist/libs/asm.jar"
echo c213 > "$T/dist/clients/1.21.3/corelix-client.jar"; echo c201 > "$T/dist/clients/1.20.1/corelix-client.jar"
echo fc > "$T/dist/fabricore/corelix-fabricore.jar"
printf '1.21.3\n1.20.1\n' > "$T/dist/versions.txt"
echo '{"profiles":{"old":{"name":"Old","lastVersionId":"1.20.1"}},"version":3}' > "$T/mc/launcher_profiles.json"
bash "$ROOT/scripts/build-installer.sh" "$T/dist" v9.9.9 "$T/inst.jar"

# 1.20.1 без FabriCore
java -jar "$T/inst.jar" --nogui --no-download --mc 1.20.1 --dir "$T/mc"
for f in libraries/dev/corelix/corelix-loader/9.9.9/corelix-loader-9.9.9.jar mods/corelix-core.jar mods/corelix-client.jar corelix/libs/asm.jar versions/corelix-1.20.1/corelix-1.20.1.json; do
  [ -f "$T/mc/$f" ] || { echo "НЕТ $f"; exit 1; }
done
[ "$(cat "$T/mc/mods/corelix-client.jar")" = c201 ] || { echo "в mods не клиент 1.20.1"; exit 1; }
[ ! -e "$T/mc/mods/corelix-fabricore.jar" ] || { echo "FabriCore поставился без флага"; exit 1; }
python3 - "$T/mc" <<'PY'
import json, sys
mc = sys.argv[1]
v = json.load(open(mc + "/versions/corelix-1.20.1/corelix-1.20.1.json"))
assert v["inheritsFrom"] == "1.20.1" and v["mainClass"] == "dev.corelix.loader.CorelixMain", v
assert v["libraries"][0]["name"] == "dev.corelix:corelix-loader:9.9.9"
assert "-Dcorelix.mc=1.20.1" in v["arguments"]["jvm"], v
p = json.load(open(mc + "/launcher_profiles.json"))
assert "old" in p["profiles"] and p["profiles"]["corelix-1.20.1"]["lastVersionId"] == "corelix-1.20.1", p
assert p["version"] == 3
print("установщик: файлы, версия и профиль в порядке")
PY

# другая версия + FabriCore, в ту же папку: клиент заменяется
java -jar "$T/inst.jar" --nogui --no-download --mc 1.21.3 --fabricore --dir "$T/mc"
[ "$(cat "$T/mc/mods/corelix-client.jar")" = c213 ] || { echo "клиент не заменился"; exit 1; }
[ -f "$T/mc/mods/corelix-fabricore.jar" ] || { echo "нет FabriCore"; exit 1; }
# повторная установка без флага убирает FabriCore
java -jar "$T/inst.jar" --nogui --no-download --mc 1.21.3 --dir "$T/mc"
[ ! -e "$T/mc/mods/corelix-fabricore.jar" ] || { echo "FabriCore не убрался"; exit 1; }
# версии, которой нет в установщике
if java -jar "$T/inst.jar" --nogui --no-download --mc 1.19.4 --dir "$T/mc2" 2>/dev/null; then echo "должна быть ошибка"; exit 1; fi

# порядок списка версий (без сети)
mkdir -p "$T/rt"
javac -d "$T/rt" $(find "$ROOT/installer/src" -name '*.java') "$ROOT/scripts/fixtures/installer/ReleasesTest.java"
java -cp "$T/rt" dev.corelix.installer.ReleasesTest

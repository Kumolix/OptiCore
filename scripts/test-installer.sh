#!/usr/bin/env bash
# Проверка установщика без сети: собирает его из фиктивного бандла, ставит в пустую папку и проверяет результат.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
T="$(mktemp -d)"
mkdir -p "$T/dist/mods" "$T/dist/libs" "$T/dist/mappings" "$T/mc"
echo x > "$T/dist/corelix-loader.jar"; echo x > "$T/dist/mods/corelix-core.jar"; echo x > "$T/dist/libs/asm.jar"; echo x > "$T/dist/mappings/intermediary.tiny"
echo '{"profiles":{"old":{"name":"Old","lastVersionId":"1.20.1"}},"version":3}' > "$T/mc/launcher_profiles.json"
bash "$ROOT/scripts/build-installer.sh" "$T/dist" v9.9.9 1.21.3 "$T/inst.jar"
java -jar "$T/inst.jar" --nogui --no-download --dir "$T/mc"
for f in libraries/dev/corelix/corelix-loader/9.9.9/corelix-loader-9.9.9.jar mods/corelix-core.jar corelix/libs/asm.jar mappings/intermediary.tiny versions/corelix-1.21.3/corelix-1.21.3.json; do
  [ -f "$T/mc/$f" ] || { echo "НЕТ $f"; exit 1; }
done
python3 - "$T/mc" <<'PY'
import json, sys
mc = sys.argv[1]
v = json.load(open(mc + "/versions/corelix-1.21.3/corelix-1.21.3.json"))
assert v["inheritsFrom"] == "1.21.3" and v["mainClass"] == "dev.corelix.loader.CorelixMain", v
assert v["libraries"][0]["name"] == "dev.corelix:corelix-loader:9.9.9"
p = json.load(open(mc + "/launcher_profiles.json"))
assert "old" in p["profiles"] and p["profiles"]["corelix-1.21.3"]["lastVersionId"] == "corelix-1.21.3", p
assert p["version"] == 3
print("установщик: файлы, версия и профиль в порядке")
PY

# порядок списка версий (без сети)
mkdir -p "$T/rt"
javac -d "$T/rt" $(find "$ROOT/installer/src" -name '*.java') "$ROOT/scripts/fixtures/installer/ReleasesTest.java"
java -cp "$T/rt" dev.corelix.installer.ReleasesTest

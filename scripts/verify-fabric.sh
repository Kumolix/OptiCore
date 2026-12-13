#!/usr/bin/env bash
# Проверка перевода Intermediary -> Mojang на настоящих маппингах (нужна сеть: Mojang и maven.fabricmc.net, поэтому в CI).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MC="${1:-$(grep '^minecraftVersion=' "$ROOT/gradle.properties" | cut -d= -f2)}"
W="${CORELIX_VERIFY_DIR:-$(mktemp -d)}"
bash "$ROOT/scripts/fetch-client.sh" "$MC" "$W" >/dev/null
curl -fsSL "https://maven.fabricmc.net/net/fabricmc/intermediary/$MC/intermediary-$MC-v2.jar" -o "$W/intermediary.jar"
python3 - "$W" <<'PY'
import sys, zipfile
w = sys.argv[1]
with zipfile.ZipFile(w + "/intermediary.jar") as z:
    open(w + "/intermediary.tiny", "wb").write(z.read("mappings/mappings.tiny"))
PY
REMAP="$(ls "$ROOT"/remap/build/libs/corelix-remap*.jar | head -1)"
java -Xmx2g -cp "$REMAP" dev.corelix.remap.Cli verify-fabric "$W/client.txt" "$W/intermediary.tiny"

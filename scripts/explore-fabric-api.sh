#!/usr/bin/env bash
# Разведка: подключается ли настоящий Fabric API через FabriCore и что ломается. Не блокирует сборку, только печатает.
# Нужна сеть (Mojang, maven.fabricmc.net), запускается вручную в CI (workflow explore).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MC="$(grep '^minecraftVersion=' "$ROOT/gradle.properties" | cut -d= -f2)"
LOADER="$ROOT/loader/build/libs/corelix-loader.jar"
REMAP="$ROOT/remap/build/libs/corelix-remap.jar"
BUNDLE="$ROOT/mixin-support/build/bundle"
FIX="$ROOT/scripts/fixtures/fabricmod"
W="${CORELIX_VERIFY_DIR:-$(mktemp -d)}"
bash "$ROOT/scripts/fetch-client.sh" "$MC" "$W" >/dev/null
curl -fsSL "https://maven.fabricmc.net/net/fabricmc/intermediary/$MC/intermediary-$MC-v2.jar" -o "$W/intermediary.jar"
python3 - "$W" "$MC" <<'PY'
import sys, zipfile, re, urllib.request
w, mc = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(w + "/intermediary.jar") as z:
    open(w + "/intermediary.tiny", "wb").write(z.read("mappings/mappings.tiny"))
meta = urllib.request.urlopen("https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml", timeout=60).read().decode()
vers = [v for v in re.findall(r"<version>([^<]+)</version>", meta) if v.endswith("+" + mc)]
print("fabric-api versions for", mc, ":", vers[-3:])
v = vers[-1]
url = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{v}/fabric-api-{v}.jar"
open(w + "/fabric-api.jar", "wb").write(urllib.request.urlopen(url, timeout=120).read())
print("downloaded", url)
PY
python3 - "$W" <<'PY'
import sys, re
w = sys.argv[1]
tiny = open(w + "/intermediary.tiny").read().split("\n")
hits = [l for l in tiny if l.startswith("c\t") and "class_8197" in l and "class_5305" in l]
print("TINY:", hits[:6])
moj = open(w + "/client.txt").read().split("\n")
for h in hits[:3]:
    obf = h.split("\t")[1]
    print("MOJMAP for", obf, ":", [l for l in moj if l.endswith(" -> " + obf + ":")][:2])
PY
MCLIBS="$(ls "$W"/libs/*.jar | tr '\n' ':')"
LIBS="$W/explore-libs"; rm -rf "$LIBS"; mkdir -p "$LIBS"; cp "$BUNDLE"/*.jar "$REMAP" "$LIBS/"
B="$W/explore-build"; rm -rf "$B"; mkdir -p "$B"
javac -nowarn -cp "$REMAP" -d "$B" "$FIX/FabricCheckMain.java"
G="$W/explore-game"; rm -rf "$G"; mkdir -p "$G/mods" "$G/mappings"
cp "$W/fabric-api.jar" "$G/mods/"
cp "$W/intermediary.tiny" "$G/mappings/intermediary.tiny"
cp "$ROOT/core/build/libs/corelix-core.jar" "$ROOT/fabricore/build/libs/corelix-fabricore.jar" "$G/mods/"
java -Xmx2g -Dcorelix.platform=desktop -Dcorelix.libs="$LIBS" -Dcorelix.mappings="$W/client.txt" \
  -Dcorelix.cache="$W/explore-cache" -Dcorelix.mainClass=FabricCheckMain \
  -cp "$LOADER:$B:$W/client.jar:$MCLIBS" dev.corelix.loader.CorelixMain --gameDir "$G" 2>&1 | tail -150
echo "explore finished (exit status of the game run is not checked)"

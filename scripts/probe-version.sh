#!/usr/bin/env bash
# Разведка версии Minecraft: сколько классов клиентского мода (миксины, экраны) собирается против этой версии.
# Нужна сеть (Mojang) и предварительно: gradle build && gradle :mixin-support:bundle
# Использование: bash scripts/probe-version.sh <версия Minecraft>
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MC="$1"
W="${CORELIX_VERIFY_DIR:-$(mktemp -d)}/$MC"
mkdir -p "$W"
LOADER="$ROOT/loader/build/libs/corelix-loader.jar"
REMAP="$ROOT/remap/build/libs/corelix-remap.jar"
BUNDLE="$ROOT/mixin-support/build/bundle"
CORE="$ROOT/core/build/libs/corelix-core.jar"

if ! bash "$ROOT/scripts/fetch-client.sh" "$MC" "$W" > "$W/fetch.log" 2>&1; then
  echo "PROBE $MC: нет данных ($(tail -1 "$W/fetch.log"))"
  exit 0
fi
if ! java -Xmx3g -cp "$REMAP" dev.corelix.remap.Cli remap "$W/client.jar" "$W/client.txt" "$W/client-mojmap.jar" > "$W/remap.log" 2>&1; then
  echo "PROBE $MC: ремап клиента не прошёл: $(tail -2 "$W/remap.log" | tr '\n' ' ')"
  exit 0
fi
MIXIN_JAR="$(ls "$BUNDLE"/sponge-mixin-*.jar | head -1)"
MCLIBS="$(ls "$W"/libs/*.jar | tr '\n' ':')"
CP="$W/client-mojmap.jar:$MIXIN_JAR:$LOADER:$CORE:$MCLIBS"
ok=0; bad=0; failed=""
for f in $(find "$ROOT/client/src" -name '*.java' | sort); do
  name="$(basename "$f" .java)"
  case "$f" in */lod/*|*Lod*) continue;; esac   # LOD для других версий пока не делаем
  out="$W/out-$name"; rm -rf "$out"; mkdir -p "$out"
  if javac -proc:none -nowarn -implicit:none -sourcepath "$ROOT/client/src" -cp "$CP" -d "$out" "$f" > "$W/c-$name.log" 2>&1; then
    ok=$((ok+1))
  else
    bad=$((bad+1)); failed="$failed $name"
    echo "  FAIL $name: $(grep -m1 'error:' "$W/c-$name.log" | sed 's/^.*error: //')"
  fi
done
echo "PROBE $MC: собирается $ok, не собирается $bad:$failed"

#!/usr/bin/env bash
# Собирает установщик для официального лаунчера: dist/ (бандл) + код installer -> corelix-installer.jar.
# Использование: scripts/build-installer.sh <папка dist> <тег> <версия Minecraft> <выходной jar>
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DIST="$(cd "$1" && pwd)"; TAG="$2"; MC="$3"; OUT="$(realpath -m "$4")"
W="$(mktemp -d)"
mkdir -p "$W/classes" "$W/classes/bundle"
javac -d "$W/classes" $(find "$ROOT/installer/src" -name '*.java')
cp "$ROOT/installer/resources/corelix-icon.png" "$W/classes/corelix-icon.png"
cp "$DIST/corelix-loader.jar" "$W/classes/bundle/corelix-loader.jar"
echo "$TAG" > "$W/classes/bundle/VERSION"
echo "$MC" > "$W/classes/bundle/MC_VERSION"
: > "$W/classes/bundle/files.txt"
for sub in mods libs mappings; do
  [ -d "$DIST/$sub" ] || continue
  while IFS= read -r f; do
    rel="${f#$DIST/}"
    mkdir -p "$W/classes/bundle/$(dirname "$rel")"
    cp "$f" "$W/classes/bundle/$rel"
    echo "$rel" >> "$W/classes/bundle/files.txt"
  done < <(find "$DIST/$sub" -type f)
done
printf 'Main-Class: dev.corelix.installer.Installer\n' > "$W/manifest.txt"
jar --create --file "$OUT" --manifest "$W/manifest.txt" -C "$W/classes" .
echo "установщик: $OUT ($(du -h "$OUT" | cut -f1))"

#!/usr/bin/env bash
# Собирает файлы релиза в папку release/ (нужен CI: сеть к Mojang). Предварительно: gradle build :mixin-support:bundle
# Состав: corelix-bundle.zip(+.sha256), corelix-fabricore.jar(+.sha256), corelix-versions.txt, corelix-installer-<тег>.jar
# Использование: scripts/build-release.sh <тег>
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
TAG="$1"
rm -rf dist release; mkdir -p dist/mods dist/libs dist/clients release
cp loader/build/libs/corelix-loader.jar dist/
cp core/build/libs/corelix-core.jar dist/mods/
cp mixin-support/build/bundle/*.jar remap/build/libs/corelix-remap.jar dist/libs/
echo "$TAG" > dist/VERSION
: > dist/versions.txt
for V in $(grep -v '^#' client/versions.conf | grep -v '^$' | cut -d'|' -f1); do
  echo "=== $V"
  CORELIX_VERIFY_DIR="${RUNNER_TEMP:-/tmp}/mc-$V" bash scripts/build-client-mod.sh "$V"
  mkdir -p "dist/clients/$V"
  cp client/build/corelix-client.jar "dist/clients/$V/"
  echo "$V" >> dist/versions.txt
done
# FabriCore: отдельный необязательный файл (в бандл и в моды по умолчанию не попадает)
mkdir -p dist/fabricore
cp fabricore/build/libs/corelix-fabricore.jar dist/fabricore/
cp fabricore/build/libs/corelix-fabricore.jar release/corelix-fabricore.jar
bash scripts/build-installer.sh dist "$TAG" "release/corelix-installer-${TAG}.jar"
# бандл для лаунчеров (Mobilix): без FabriCore, он идёт отдельным файлом
rm -rf dist/fabricore
(cd dist && zip -qr ../release/corelix-bundle.zip .)
cp dist/versions.txt release/corelix-versions.txt
(cd release && for f in corelix-bundle.zip corelix-fabricore.jar; do sha256sum "$f" | cut -d' ' -f1 > "$f.sha256"; done)
ls -l release
# сквозная проверка бандла: загрузчик сам находит клиентский мод по версии игры
bash scripts/test-bundle.sh release/corelix-bundle.zip 1.21.3
bash scripts/test-bundle.sh release/corelix-bundle.zip 1.20.1

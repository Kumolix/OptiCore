#!/usr/bin/env bash
# Проверка access widener и вырезания @Environment(SERVER) без игры. Нужен собранный remap (gradle build).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REMAP="$ROOT/remap/build/libs/corelix-remap.jar"
O="$(mktemp -d)"
javac -nowarn -d "$O" -cp "$REMAP" \
  "$ROOT/loader/src/main/java/dev/corelix/api/ClassTransformer.java" \
  "$ROOT/fabricore/src/main/java/dev/corelix/fabricore/AccessWideners.java" \
  "$ROOT/scripts/fixtures/fabricore/dev/corelix/remap/FabricModRemapperTestAccess.java" \
  "$ROOT/scripts/fixtures/fabricore/FabricoreTest.java"
java -cp "$O:$REMAP" dev.corelix.fabricore.FabricoreTest

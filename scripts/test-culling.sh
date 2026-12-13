#!/usr/bin/env bash
# Проверка логики окклюзии сущностей без Minecraft.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
O="$(mktemp -d)"
javac -d "$O" "$ROOT/core/src/main/java/dev/corelix/core/EntityCulling.java" "$ROOT/scripts/fixtures/culling/CullingTest.java"
java -cp "$O" dev.corelix.core.CullingTest

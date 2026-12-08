#!/usr/bin/env bash
# Проверка логики LOD (таблица процентов, сетка) без Minecraft.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
O="$(mktemp -d)"
C="$ROOT/core/src/main/java/dev/corelix/core"
javac -d "$O" "$C/LodSettings.java" "$C/LodStore.java" "$C/LodMesher.java" "$C/LodColors.java" "$C/MobAiThrottle.java" "$ROOT/scripts/fixtures/culling/LodTest.java"
java -cp "$O" dev.corelix.core.LodTest

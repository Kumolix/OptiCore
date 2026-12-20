#!/usr/bin/env bash
# Собирает мод corelix-client (миксины на классы Minecraft) против настоящего клиента в именах Mojang.
# Нужна сеть (Mojang) и предварительно: gradle build && gradle :mixin-support:bundle
# Результат: client/build/corelix-client.jar. Использование: bash scripts/build-client-mod.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MC="${1:-$(grep '^minecraftVersion=' "$ROOT/gradle.properties" | cut -d= -f2)}"
VERSION="$(grep '^corelixVersion=' "$ROOT/gradle.properties" | cut -d= -f2)"
LOADER="$ROOT/loader/build/libs/corelix-loader.jar"
REMAP="$ROOT/remap/build/libs/corelix-remap.jar"
BUNDLE="$ROOT/mixin-support/build/bundle"

W="${CORELIX_VERIFY_DIR:-$(mktemp -d)}"
bash "$ROOT/scripts/fetch-client.sh" "$MC" "$W"
[ -f "$W/client-mojmap.jar" ] || java -Xmx2g -cp "$REMAP" dev.corelix.remap.Cli remap "$W/client.jar" "$W/client.txt" "$W/client-mojmap.jar"

MIXIN_JAR="$(ls "$BUNDLE"/sponge-mixin-*.jar | head -1)"
MCLIBS="$(ls "$W"/libs/*.jar | tr '\n' ':')"
B="$ROOT/client/build/classes"
rm -rf "$ROOT/client/build"; mkdir -p "$B"

# Параметры версии из client/versions.conf; для неизвестной версии: Java 21, полный профиль
JAVA=21; PROFILE=full; OVERLAYS=""; EXCLUDE=""
row="$(grep "^$MC|" "$ROOT/client/versions.conf" || true)"
if [ -n "$row" ]; then IFS='|' read -r _ JAVA PROFILE OVERLAYS EXCLUDE <<<"$row"; fi
echo "Minecraft $MC: Java $JAVA, профиль $PROFILE, наложения '$OVERLAYS', исключено '$EXCLUDE'"

SRC="$ROOT/client/build/src"; mkdir -p "$SRC"
cp -r "$ROOT/client/src/." "$SRC/"
for o in ${OVERLAYS//,/ }; do cp -r "$ROOT/client/compat/$o/." "$SRC/"; done
LITE_EXCLUDE="ClientChunkCacheMixin,IntegratedServerMixin,OptionsMixin,LodGameRendererMixin,LodLevelRendererMixin"
if [ "$PROFILE" = lite ]; then
  rm -rf "$SRC/dev/corelix/client/lod"
  EXCLUDE="$LITE_EXCLUDE${EXCLUDE:+,$EXCLUDE}"
fi
if [ "$PROFILE" = lite ]; then
  # счётчики GL: в других версиях часть методов GlStateManager другая, поэтому цели необязательные
  for m in GlStateManagerMixin LevelRendererMixin; do
    sed -i -E 's/@At\("(HEAD|RETURN)"\)\)/@At("\1"), require = 0)/' "$SRC/dev/corelix/client/mixin/$m.java"
  done
fi
if [ "$PROFILE" = legacy ]; then
  # только безопасное подмножество: без интерфейса, LOD и миксинов, чьи цели сильно отличаются между версиями
  KEEP=" MobAiMixin MinecraftMixin DebugScreenOverlayMixin MinecraftCrashMixin TitleScreenMixin PauseScreenMixin "
  rm -rf "$SRC/dev/corelix/client/lod"
  rm -f "$SRC"/dev/corelix/client/gui/{GearButton,IconGfx,ModsScreen,SettingsScreen,Backdrop}.java
  EXCLUDE=""
  for f in "$SRC"/dev/corelix/client/mixin/*.java; do
    n="$(basename "$f" .java)"
    case "$KEEP" in *" $n "*) ;; *) EXCLUDE="$EXCLUDE${EXCLUDE:+,}$n";; esac
  done
fi
for x in ${EXCLUDE//,/ }; do rm -f "$SRC/dev/corelix/client/mixin/$x.java"; done

javac -proc:none -nowarn --release "$JAVA" -cp "$W/client-mojmap.jar:$MIXIN_JAR:$LOADER:$ROOT/core/build/libs/corelix-core.jar:$MCLIBS" -d "$B" $(find "$SRC" -name '*.java')

python3 - "$ROOT/client/resources" "$B" "$VERSION" "$JAVA" "$EXCLUDE" <<'PY'
import sys, os, json, shutil
res, out, version, java, exclude = sys.argv[1:6]
excl = set(x for x in exclude.split(',') if x)
for f in os.listdir(res):
    src = os.path.join(res, f)
    if f.endswith('.png'):
        shutil.copy(src, out)
        continue
    text = open(src, encoding='utf-8').read().replace('${version}', version)
    if f.endswith('.mixins.json'):
        d = json.loads(text)
        d['compatibilityLevel'] = 'JAVA_' + java
        for k in ('mixins', 'client', 'server'):
            if k in d:
                d[k] = [m for m in d[k] if m not in excl]
        text = json.dumps(d, indent=2)
    open(os.path.join(out, f), 'w', encoding='utf-8').write(text)
PY
[ "$PROFILE" != full ] && echo "$PROFILE" > "$B/corelix.lite"
# классы Minecraft, которые из-за исключённых миксинов патчить не нужно (для verify-mixin.sh)
: > "$ROOT/client/build/optional.txt"
if [ "$PROFILE" = legacy ]; then
  # у legacy проверяется только Mob и F3, остальные классы клиента патчить не нужно
  printf '%s\n' net.minecraft.client.multiplayer.ClientPacketListener com.mojang.blaze3d.platform.GlStateManager net.minecraft.client.renderer.GameRenderer net.minecraft.client.renderer.LevelRenderer net.minecraft.client.gui.Gui net.minecraft.server.level.ChunkMap net.minecraft.client.gui.screens.PauseScreen net.minecraft.server.level.DistanceManager net.minecraft.client.renderer.entity.EntityRenderDispatcher net.minecraft.client.multiplayer.ClientLevel net.minecraft.client.Options net.minecraft.client.server.IntegratedServer net.minecraft.client.multiplayer.ClientChunkCache >> "$ROOT/client/build/optional.txt"
fi
for x in ${EXCLUDE//,/ }; do
  case "$x" in
    ClientChunkCacheMixin) echo net.minecraft.client.multiplayer.ClientChunkCache;;
    IntegratedServerMixin) echo net.minecraft.client.server.IntegratedServer;;
    OptionsMixin) echo net.minecraft.client.Options;;
    GlStateManagerMixin) echo com.mojang.blaze3d.platform.GlStateManager;;
    EntityRenderDispatcherMixin) echo net.minecraft.client.renderer.entity.EntityRenderDispatcher;;
    DebugScreenOverlayMixin) echo net.minecraft.client.gui.components.DebugScreenOverlay;;
    PauseScreenMixin) echo net.minecraft.client.gui.screens.PauseScreen;;
    LevelRendererMixin) echo net.minecraft.client.renderer.LevelRenderer;;
  esac >> "$ROOT/client/build/optional.txt"
done
jar cf "$ROOT/client/build/corelix-client.jar" -C "$B" .
echo "собрано: client/build/corelix-client.jar ($VERSION, Minecraft $MC)"

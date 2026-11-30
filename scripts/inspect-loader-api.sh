#!/usr/bin/env bash
# Печатает публичные сигнатуры API настоящего Fabric Loader (нужна сеть, запускается в CI через workflow explore).
set -uo pipefail
W="$(mktemp -d)"
python3 - "$W" <<'PY'
import sys, re, urllib.request
w = sys.argv[1]
meta = urllib.request.urlopen("https://maven.fabricmc.net/net/fabricmc/fabric-loader/maven-metadata.xml", timeout=60).read().decode()
vers = re.findall(r"<version>(0\.16\.[0-9]+)</version>", meta)
v = vers[-1]
print("fabric-loader", v)
url = f"https://maven.fabricmc.net/net/fabricmc/fabric-loader/{v}/fabric-loader-{v}.jar"
open(w + "/loader.jar", "wb").write(urllib.request.urlopen(url, timeout=120).read())
PY
unzip -l "$W/loader.jar" | grep -E "net/fabricmc/(api|loader/api)/" | awk '{print $4}' | head -100
for c in net.fabricmc.loader.api.FabricLoader net.fabricmc.loader.api.ModContainer net.fabricmc.loader.api.metadata.ModMetadata net.fabricmc.loader.api.Version net.fabricmc.loader.api.metadata.ModOrigin net.fabricmc.loader.api.metadata.ContactInformation net.fabricmc.loader.api.metadata.CustomValue; do
  echo "=== $c"; javap -public -cp "$W/loader.jar" "$c" 2>&1 | head -80
done
echo "=== FabricLoader.getInstance bytecode"
javap -c -p -cp "$W/loader.jar" net.fabricmc.loader.api.FabricLoader 2>&1 | grep -A6 "getInstance"

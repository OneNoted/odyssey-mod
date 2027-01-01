#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
name=${1:-settings} out=build/ui classes=build/ui/classes
[[ $out/classpath -nt build.gradle.kts ]] || ./gradlew -q uiSetup
sources=(src/main/java/odyssey/ui src/main/java/odyssey/settings src/main/java/odyssey/lookup src/main/java/odyssey/home src/main/java/odyssey/hud src/main/java/odyssey/level src/main/java/odyssey/map src/main/java/odyssey/net src/main/java/odyssey/chat src/main/java/odyssey/shop src/main/java/odyssey/report src/main/java/odyssey/sidebar build/mc26/brand/java src/look/java src/preview/java)
if [[ ! -f $classes/done || -n $(find "${sources[@]}" -newer $classes/done -print -quit) ]]; then
    rm -rf $classes
    find "${sources[@]}" -name '*.java' -print0 | xargs -0 javac -proc:none -implicit:none -g:none -nowarn --release 21 -cp "$(<$out/classpath)" -d $classes
    touch $classes/done
fi
color() { sed -n "s/^$1 *= *\"\\(#[0-9A-Fa-f]*\\)\".*/\\1/p" ../branding.toml; }
export LIBGL_ALWAYS_SOFTWARE=1 EGL_PLATFORM=surfaceless __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json
exec java ${UI_JVM:-} -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xshare:auto -Djava.awt.headless=true --enable-native-access=ALL-UNNAMED \
    -cp "$classes:src/main/resources:src/preview/resources:$(<$out/classpath)" odyssey.preview.Preview "$name" "$out" "$(<$out/client)" "$(color main)" "$(color accent)" ${2:+"$2"}

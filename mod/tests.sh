#!/usr/bin/env bash
set -uo pipefail
cd "$(dirname "$0")"
java=${JAVA_HOME:-$HOME/.local/share/mise/installs/java/temurin-25}/bin
exec 9>"${XDG_RUNTIME_DIR:-/tmp}/odyssey-tests.lock"
flock 9
until (($(awk '/MemAvailable/ {print $2}' /proc/meminfo) > 4000000)); do
    echo "Waiting for 4 GB of free memory" >&2
    sleep 10
done
[[ -d build/mc26/brand ]] || ./gradlew -q --no-daemon :mc26:brand || exit 1
out=$(mktemp -d)
trap 'rm -r "$out"' EXIT
jars=$(find ~/.gradle/caches/modules-2 \( -name 'junit-platform-console-standalone-6*.jar' -o -name 'gson-2*.jar' -o -name 'lwjgl*.jar' \) ! -name '*sources*' | tr '\n' ':')
mapfile -t classes < <(cd src/test/java && find . -name '*Test.java' ! -name JarTest.java | sed 's/^\.\///; s/\.java$//; s/\//./g' | grep -E "$(IFS='|'; echo "${*:-.}")")
"$java/javac" -J-Xmx500m -proc:none -Xlint:all,-classfile,-processing,-serial,-this-escape,-path -Werror -d "$out" -cp "$jars" \
    -sourcepath build/mc26/brand/java:src/test/java:src/main/java:src/preview/java:src/look/java \
    $(find src/test/java -name "*Test.java" ! -name JarTest.java) src/test/java/odyssey/{Tidy,Unchanged}.java $(find src/main/java/*/{ui,lookup,map} -name '*.java') >"$out/javac" 2>&1 || {
    grep -v '^Note' "$out/javac"
    exit 1
}
one() {
    LIBGL_ALWAYS_SOFTWARE=1 EGL_PLATFORM=surfaceless __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json timeout 120 "$java/java" -Xmx400m -Djava.awt.headless=true -Dorg.lwjgl.system.SharedLibraryExtractPath="$out/lwjgl-$1" -Djdk.net.hosts.file=src/test/hosts -Dgoldens=src/test/goldens \
        -Dframes=../protocol/v3/frames.json -Dbranding=../branding.toml --enable-native-access=ALL-UNNAMED \
        -cp "$out:src/main/resources:src/test/resources:src/preview/resources:$jars" org.junit.platform.console.ConsoleLauncher execute \
        --select-class "$1" --disable-banner --details=tree --disable-ansi-colors >"$out/$1.log" 2>&1
    grep -q 'tests successful' "$out/$1.log" || echo "✘ did not finish" >>"$out/$1.log"
    grep '✘' "$out/$1.log" | sed "s/^/${1##*.} /"
}
export -f one
export out java jars
printf '%s\n' "${classes[@]}" | xargs -P 4 -I{} bash -c 'one {}' | tee "$out/failed"
echo "$(cat "$out"/*Test.log | awk '/tests successful/ {n += $2} END {print n + 0}') tests passed in ${#classes[@]} classes"
[[ ! -s $out/failed ]]

#!/usr/bin/env bash
set -euo pipefail
usage="play.sh vulkan|opengl|1.21.11 [STEPS] [OUT]   steps: together,bridge,bad,hall,guard,release,faces,home,homestanding,homevisitor,homequests,homepages,outside,chatload,tour,reload,broken,wynn,scales,measure,vulkanmod,hud,hudspeed,hudclip,keys,pages,map,mapscreens,mappaint,mapguard,maptwo,mapland,mapspeed,sidebar,sideuses,sidecreative,sidetip,sidewall,sideset,under,refused,clipboard,mapclip,sideclip,rewards,commands,guest,others (needs PLAY_MODS=folder)   PLAY_SIZE=2560x1440 sets the window"
target=${1:?$usage} steps=${2:-tour,reload} size=${PLAY_SIZE:-1920x1080} here=$(cd "$(dirname "$0")" && pwd)
if [[ $steps == *hall* ]]; then echo "[play] Hall commit $(git -C "$here" rev-parse HEAD)"; fi
out=$(realpath -m "${3:-$here/build/play/$target}") project=mc26 api=(--graphicsBackend "$target")
case $target in
vulkan | opengl) ;;
1.21.11) project=mc1_21_11 api=() ;;
*) echo "$usage" >&2 && exit 2 ;;
esac
rm -rf "$out" && mkdir -p "$out/run/resourcepacks" "$out/run/config"
slug=$(sed -n 's/^slug *= *"\(.*\)"/\1/p' "$here/../branding.toml")
for kind in syntax link empty; do
    shaders=$out/run/resourcepacks/broken-$kind/assets/$slug/shaders
    mkdir -p "$shaders"
    echo '{"pack":{"description":"broken","min_format":15,"max_format":999}}' >"$out/run/resourcepacks/broken-$kind/pack.mcmeta"
    cp "$here/src/main/resources/assets/brand/shaders/ui.fsh" "$shaders/"
done
sed -i 's/^void main() {/void main() { this is not glsl;/' "$out/run/resourcepacks/broken-syntax/assets/$slug/shaders/ui.fsh"
sed -i 's/^AT(1) flat in vec4 vRect;/AT(1) flat in ivec3 vRect0; vec4 vRect = vec4(1.0);/' "$out/run/resourcepacks/broken-link/assets/$slug/shaders/ui.fsh"
sed -i 's/^    color.a \*= vLight.x.*/    color.a = 0.0;/' "$out/run/resourcepacks/broken-empty/assets/$slug/shaders/ui.fsh"
pack=${WYNN_PACK:-}
wants='rewards|guest|others|keys|wynn|clip|scales|lookup|hud|speed|side|pace|home|outside|pages|under|refused|clipboard|together'
if [[ $steps =~ $wants ]]; then
    : "${pack:?Set WYNN_PACK to the zip of the Wynncraft resource pack}"
    ln -s "$pack" "$out/run/resourcepacks/wynncraft.zip"
    echo "[prefix]$(dirname "$pack")" >"$out/run/allowed_symlinks.txt"
fi
printf '%s\n' onboardAccessibility:false tutorialStep:none narrator:0 soundCategory_master:0.0 pauseOnLostFocus:false enableVsync:false maxFps:250 >"$out/run/options.txt"
echo "127.0.0.1 localhost" >"$out/hosts"
if [[ $steps == *bad* || $steps == *bridge* || $steps == *chatload* || $steps == *hall* ]]; then python3 "$here/src/play/bridge.py" "$out/run"; fi
if [[ $steps == *home* || $steps == *together* || $steps == *pages* ]]; then
    python3 "$here/src/play/bridge.py" "$out/run"
    python3 "$here/src/play/home.py" "$out/run"
fi
mkdir -p "$out/run/mods"
slug=$(sed -n 's/^slug *= *"\(.*\)".*/\1/p' ../branding.toml)
[[ -z ${PLAY_LOOKUP:-} ]] || install -D "$PLAY_LOOKUP" "$out/run/.$slug-cache/lookup.bin"
[[ $steps != *sky* && $steps != *pages* && $steps != *rewards* || $steps == *sky-first* || $steps == *sky-early* || $steps == *sky-none* ]] || { mkdir -p "$out/run/.$slug-cache" && touch "$out/run/.$slug-cache/level"; }
if [[ ,$steps, == *,homepages,* ]]; then
    : "${PLAY_LOOKUP:?homepages needs PLAY_LOOKUP=lookup.bin}" "${PLAY_LAND:?homepages needs PLAY_LAND=folder with the finished land-*.bin}"
fi
if [[ -n ${PLAY_LAND:-} ]]; then mkdir -p "$out/run/.$slug-cache/land" && cp "$PLAY_LAND"/land-*.bin "$out/run/.$slug-cache/land/"; fi
[[ -z ${PLAY_MODS:-} ]] || cp "$PLAY_MODS"/*.jar "$out/run/mods/"
[[ -z ${PLAY_RUN:-} ]] || cp -R "$PLAY_RUN"/. "$out/run/"
if [[ $steps == *vulkanmod* && -z ${PLAY_MODS:-} ]]; then
    mkdir "$out/fake" && echo '{"schemaVersion":1,"id":"vulkanmod","version":"0"}' >"$out/fake/fabric.mod.json"
    jar --create --file "$out/run/mods/vulkanmod.jar" -C "$out/fake" .
fi

export ALSOFT_DRIVERS=null XDG_RUNTIME_DIR=${XDG_RUNTIME_DIR:-/run/user/$(id -u)}
card=$({ grep -lx 0x10de /sys/class/drm/renderD*/device/vendor 2>/dev/null || true; } | cut -d/ -f5 | head -1)
[[ -z ${PLAY_SOFTWARE:-} ]] || card=
if [[ -n $card ]]; then
    export __GLX_VENDOR_LIBRARY_NAME=nvidia VK_DRIVER_FILES=/usr/share/vulkan/icd.d/nvidia_icd.json __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/10_nvidia.json
    export WLR_RENDERER=gles2 WLR_RENDER_DRM_DEVICE=/dev/dri/$card
else
    export LIBGL_ALWAYS_SOFTWARE=1 WLR_RENDERER=pixman __GLX_VENDOR_LIBRARY_NAME=mesa __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json VK_DRIVER_FILES=/usr/share/vulkan/icd.d/lvp_icd.json
fi
for socket in /tmp/.X11-unix/X*; do
    number=${socket##*/X} number=${number%_}
    [[ ! -S $socket || -e /tmp/.X$number-lock ]] || { echo "Display :$number is in use but /tmp/.X$number-lock is missing, so the test screen would take it over" && exit 1; }
done
printf 'output HEADLESS-1 mode %s\nxwayland enable\ndefault_border none\nexec sh -c "echo export DISPLAY=\\$DISPLAY WAYLAND_DISPLAY=\\$WAYLAND_DISPLAY > %s"\n' "$size" "$out/screen" >"$out/sway"
env -u WAYLAND_DISPLAY -u DISPLAY -u SWAYSOCK WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 setsid sway --unsupported-gpu -c "$out/sway" >"$out/sway.log" 2>&1 &
screen=$! server=
trap 'kill -- -$screen ${server:+-$server} 2>/dev/null || true' EXIT
for _ in {1..80}; do [[ -s $out/screen ]] && break || sleep 0.1; done
source "$out/screen"

sync=
if [[ $target == 1.21.11 ]]; then sync=-Dfabric.client.gametest.disableNetworkSynchronizer=true; fi
if [[ ,$steps, =~ ,(home[a-z]*|faces|outside|pages|together|questsclip|levelclip), && -z ${PLAY_PORT:-} ]]; then
    PLAY_PORT=$(python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])')
    PLAY_PORT=$PLAY_PORT PYTHONDONTWRITEBYTECODE=1 setsid uv run -q --with aiohttp python -Bu "$here/src/play/home.py" >"$out/server.log" 2>&1 &
    server=$!
    for _ in {1..300}; do (exec 3<>"/dev/tcp/127.0.0.1/$PLAY_PORT") 2>/dev/null && break || sleep 0.1; done
    kill -0 $server 2>/dev/null || { echo "Not true: the test server started" && tail -n 5 "$out/server.log" && exit 1; }
fi

profile=${PLAY_PROFILE:-$out/run}
status=0
"$here/gradlew" -p "$here" --no-daemon --offline -q ":$project:play" -PplayDir="$profile" -PplayArgs="--username ${PLAY_NAME:-Player} --width ${size%x*} --height ${size#*x} ${api[*]-}" ${PLAY_JAVAS:+-Porg.gradle.java.installations.paths="$PLAY_JAVAS"} \
    -PplayJvm="-Xmx2500M -Djdk.net.hosts.file=$out/hosts -Dfabric.client.gametest -Dplay.steps=$steps -Dplay.size=$size -Dplay.port=${PLAY_PORT:-58483}${sync:+ $sync}${PLAY_JVM:+ $PLAY_JVM}" >"$out/client.log" 2>&1 </dev/null || status=$?
grep -aE '\[play\]|Using graphics (backend|device:)|simple look|Not true|AssertionError|IllegalState|GpuDeviceLoss|Mixin apply|What went wrong|error:' "$out/client.log" | sed '/\[play\] film [0-9]/d; s/^.*\[play\]/[play]/' | cut -c1-400 | awk 'NR <= 400 || /\[play\] (passed|memory|rest|longest)|Not true/'
exit $status

#!/usr/bin/env bash
# Starts an Android 16 emulator on a GitHub runner and waits until it is ready.
set -euo pipefail
cd "$(dirname "$0")/.."

readonly IMAGE="system-images;android-36;google_apis;x86_64"
export ANDROID_AVD_HOME=$HOME/avd
tools=$ANDROID_HOME/cmdline-tools/latest/bin
mkdir -p "$ANDROID_AVD_HOME" build/smoke

echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules > /dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

yes 2> /dev/null | "$tools/sdkmanager" --install emulator platform-tools "$IMAGE" > /dev/null || true
echo no | "$tools/avdmanager" create avd --force --name phone --package "$IMAGE" --device pixel_7

# A real barcode hangs on the wall of the pretend room the camera looks at.
python3 tools/barcode.py 5000157024671 build/smoke/barcode.png
poster=$PWD/build/smoke/barcode.png
nohup "$ANDROID_HOME/emulator/emulator" -avd phone -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect \
    -memory 4096 -cores 4 -camera-back virtualscene -virtualscene-poster "wall=$poster" -virtualscene-poster "table=$poster" \
    > build/smoke/emulator.log 2>&1 &

adb=$ANDROID_HOME/platform-tools/adb
timeout 300 "$adb" wait-for-device
timeout 300 "$adb" shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do "$adb" shell settings put global "$scale" 0; done
"$adb" shell input keyevent 82

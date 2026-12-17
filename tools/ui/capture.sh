#!/bin/sh
# Run the fixture-based UI checks on an explicitly selected disposable emulator.
set -eu
case "${1:-help}" in
  -h|--help|help)
    echo 'Usage: ANDROID_HOME=<sdk> capture.sh <output-directory> [emulator-serial]'
    echo 'Build assembleDebug first. Default serial: emulator-5588; never use a personal device.'
    exit 0;;
esac
project=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
output=${1:-"$project/build/ui-capture"}
serial=${2:-emulator-5588}
case "$serial" in emulator-*) ;; *) echo 'Use a disposable Android emulator serial.' >&2;exit 1;;esac
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk" ]; then echo 'Set ANDROID_HOME to the Android SDK.' >&2;exit 1;fi
android_jar=$(find "$sdk/platforms" -name android.jar | sort -V | tail -n 1)
build_tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
classes="$project/app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
mkdir -p "$output/classes" "$output/dex"
output=$(CDPATH= cd -- "$output" && pwd)
javac -source 11 -target 11 -encoding UTF-8 -cp "$android_jar:$classes" -d "$output/classes" "$project/tools/ui/GrocerIssueCapture.java"
cat > "$output/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.grocergo.capture">
 <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="37"/>
 <application android:label="GrocerGo UI Checks"/>
 <instrumentation android:name="com.example.grocergo.capture.GrocerIssueCapture" android:targetPackage="com.example.grocergo"/>
</manifest>
XML
"$build_tools/aapt2" link --manifest "$output/AndroidManifest.xml" -I "$android_jar" -o "$output/unsigned.apk"
jar cf "$output/app-classes.jar" -C "$classes" .
"$build_tools/d8" --min-api 24 --lib "$android_jar" --classpath "$output/app-classes.jar" --output "$output/dex" "$output/classes/com/example/grocergo/capture/GrocerIssueCapture.class"
(cd "$output/dex" && zip -q "$output/unsigned.apk" classes.dex)
"$build_tools/zipalign" -f 4 "$output/unsigned.apk" "$output/aligned.apk"
"$build_tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$output/capture.apk" "$output/aligned.apk"
adb="$sdk/platform-tools/adb"
port=${serial#emulator-}
case "$port" in *[!0-9]*|'') echo 'Invalid emulator port.' >&2;exit 1;;esac
"$adb" connect "127.0.0.1:$((port+1))" || true
"$adb" -s "$serial" wait-for-device
"$adb" -s "$serial" shell cmd alarm set-timezone Asia/Ho_Chi_Minh
"$adb" -s "$serial" install -r "$project/app/build/outputs/apk/debug/app-debug.apk"
"$adb" -s "$serial" install -r "$output/capture.apk"
"$adb" -s "$serial" shell am force-stop com.example.grocergo
"$adb" -s "$serial" shell rm -rf /sdcard/Android/data/com.example.grocergo/files/issue-screenshots
"$adb" -s "$serial" shell am instrument -w com.example.grocergo.capture/com.example.grocergo.capture.GrocerIssueCapture > "$output/instrumentation.log" 2>&1
cat "$output/instrumentation.log"
grep -q '^INSTRUMENTATION_CODE: -1' "$output/instrumentation.log"
mkdir -p "$output/screenshots"
"$adb" -s "$serial" pull /sdcard/Android/data/com.example.grocergo/files/issue-screenshots/. "$output/screenshots/"

#!/usr/bin/env bash
set -euo pipefail

ANDROID_SDK_ROOT_PATH="${ANDROID_SDK_ROOT:-${HOME}/Library/Android/sdk}"
ANDROID_BUILD_TOOLS="$ANDROID_SDK_ROOT_PATH/build-tools/36.1.0"
ANDROID_PLATFORM_JAR="$ANDROID_SDK_ROOT_PATH/platforms/android-36/android.jar"
ANDROID_DEBUG_KEYSTORE="${HOME}/.android/debug.keystore"
ANDROID_BUILD_OUT="$(mktemp -d "${TMPDIR:-/tmp}/cattracker-android-build.XXXXXX")"
APK_DESTINATION="app/build/outputs/apk/debug/CatTracker-debug.apk"
trap 'rm -r "$ANDROID_BUILD_OUT"' EXIT

mkdir -p \
    "$ANDROID_BUILD_OUT/compiled" \
    "$ANDROID_BUILD_OUT/gen" \
    "$ANDROID_BUILD_OUT/classes" \
    "$ANDROID_BUILD_OUT/dex" \
    "$(dirname "$APK_DESTINATION")"

"$ANDROID_BUILD_TOOLS/aapt2" compile \
    --dir app/src/main/res \
    -o "$ANDROID_BUILD_OUT/compiled/resources.zip"

# Gradle supplies the namespace automatically, standalone aapt2 needs it in the manifest.
sed 's/<manifest /<manifest package="eu.pierami.cattracker" /' app/src/main/AndroidManifest.xml > "$ANDROID_BUILD_OUT/AndroidManifest.xml"

"$ANDROID_BUILD_TOOLS/aapt2" link \
    -o "$ANDROID_BUILD_OUT/app-unsigned.apk" \
    -I "$ANDROID_PLATFORM_JAR" \
    --manifest "$ANDROID_BUILD_OUT/AndroidManifest.xml" \
    --java "$ANDROID_BUILD_OUT/gen" \
    -A app/src/main/assets \
    --min-sdk-version 26 \
    --target-sdk-version 36 \
    --version-code 33 \
    --version-name 1.32 \
    "$ANDROID_BUILD_OUT/compiled/resources.zip"

find app/src/main/java "$ANDROID_BUILD_OUT/gen" -name '*.java' -print0 \
    | xargs -0 javac \
        --release 17 \
        -encoding UTF-8 \
        -classpath "$ANDROID_PLATFORM_JAR" \
        -d "$ANDROID_BUILD_OUT/classes"

jar --create \
    --file "$ANDROID_BUILD_OUT/classes.jar" \
    -C "$ANDROID_BUILD_OUT/classes" .

"$ANDROID_BUILD_TOOLS/d8" \
    --lib "$ANDROID_PLATFORM_JAR" \
    --min-api 26 \
    --output "$ANDROID_BUILD_OUT/dex" \
    "$ANDROID_BUILD_OUT/classes.jar"

(
    cd "$ANDROID_BUILD_OUT/dex"
    zip -q -j "$ANDROID_BUILD_OUT/app-unsigned.apk" classes.dex
)

"$ANDROID_BUILD_TOOLS/zipalign" \
    -f -p 4 \
    "$ANDROID_BUILD_OUT/app-unsigned.apk" \
    "$ANDROID_BUILD_OUT/app-aligned.apk"

"$ANDROID_BUILD_TOOLS/apksigner" sign \
    --ks "$ANDROID_DEBUG_KEYSTORE" \
    --ks-key-alias androiddebugkey \
    --ks-pass pass:android \
    --key-pass pass:android \
    --out "$APK_DESTINATION" \
    "$ANDROID_BUILD_OUT/app-aligned.apk"

"$ANDROID_BUILD_TOOLS/apksigner" verify --verbose "$APK_DESTINATION"
printf 'APK created: %s\n' "$APK_DESTINATION"

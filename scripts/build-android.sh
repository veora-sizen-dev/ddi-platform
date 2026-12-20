#!/usr/bin/env bash
# Build the native Android app. Requires JDK 17 + Android SDK (platform 35,
# build-tools 35). Point JAVA_HOME / ANDROID_SDK_ROOT at your installs, e.g.:
#   JAVA_HOME=~/workspace/toolchain/jdk-17 \
#   ANDROID_SDK_ROOT=~/workspace/toolchain/android-sdk \
#   ./scripts/build-android.sh
set -euo pipefail
cd "$(dirname "$0")/../apps/driver-android"
: "${JAVA_HOME:?Set JAVA_HOME to a JDK 17 install}"
: "${ANDROID_SDK_ROOT:=${ANDROID_HOME:?Set ANDROID_SDK_ROOT to the Android SDK}}"
export PATH="$JAVA_HOME/bin:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools:$PATH"
echo "sdk.dir=$ANDROID_SDK_ROOT" > local.properties
./gradlew --no-daemon :app:assembleDevDebug :app:testDevDebugUnitTest "$@"
echo "APK: app/build/outputs/apk/dev/debug/"

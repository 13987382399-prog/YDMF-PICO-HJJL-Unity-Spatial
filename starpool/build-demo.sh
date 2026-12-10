#!/usr/bin/env bash
set -euo pipefail

# 自动选用 JDK 21（Gradle 8.13 兼容；避免 Android Studio 默认 JDK 25 报错）
if [ -d "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
elif [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
export PATH="${JAVA_HOME:-}/bin:$PATH"

./gradlew assembleDebug --console=plain --project-cache-dir=/tmp/starpool-gradle-cache

APK="app/build/outputs/apk/debug/app-debug.apk"
echo ""
echo "✅ Build succeeded: $APK"
echo "👉 Install to connected PICO headset or Emulator:"
echo "   pico-cli app install \"$APK\""
echo "   pico-cli app launch com.yidianmofa.starpool"

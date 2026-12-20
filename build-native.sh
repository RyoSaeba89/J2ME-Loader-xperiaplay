#!/bin/sh
# Builds the native libs for the Android 2.3 port with NDK r15c, the last NDK that targets API 9.
# Output goes to app/build/native/libs, which app/build.gradle.kts packages as jniLibs.
# Usage: NDK=/path/to/android-ndk-r15c ./build-native.sh [ndk-build args, e.g. -j8 or clean]
set -e
cd "$(dirname "$0")"
: "${NDK:=../tools/android-ndk-r15c}"
NDK_BUILD="$NDK/ndk-build"
[ -f "$NDK_BUILD.cmd" ] && NDK_BUILD="$NDK_BUILD.cmd"
"$NDK_BUILD" \
	NDK_PROJECT_PATH=app/build/native \
	APP_BUILD_SCRIPT=app/src/main/cpp/Android.mk \
	NDK_APPLICATION_MK=app/src/gingerbread/cpp/Application.mk \
	NDK_MODULE_PATH=app/src/gingerbread/cpp \
	NDK_OUT=app/build/native/obj \
	NDK_LIBS_OUT=app/build/native/libs \
	"$@"

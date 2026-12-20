# Android 2.3 (API 9/10) build, see build-native.sh
APP_ABI := armeabi-v7a
APP_PLATFORM := android-9
APP_STL := c++_shared
APP_CPPFLAGS := -std=c++1z -fexceptions -frtti
# sonivox .s files use unified ARM syntax (ldrshgt): needs clang integrated assembler, not GNU as
APP_ASFLAGS := -fintegrated-as

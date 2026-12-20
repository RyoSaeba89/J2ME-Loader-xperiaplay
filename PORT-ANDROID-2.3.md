# J2ME Loader 1.9.1 on Android 2.3 (API 10): technical notes

Port of upstream J2ME Loader master (4c6da843, version 1.9.1) to Android 2.3.
Target: Sony Ericsson Xperia Play R800i (Android 2.3.4, Adreno 205, armv7).

## Build

1. **Native code** (NDK r15c, the last NDK that targets API 9):
   `NDK=/path/to/android-ndk-r15c ./build-native.sh -j8`
   - Output goes to `app/build/native/libs`, packaged as jniLibs by `app/build.gradle.kts`.
   - `app/src/gingerbread/cpp/Application.mk`: armeabi-v7a, android-9, c++_shared, `-fintegrated-as` (needed by sonivox's `.s` files).
   - TinySoundFont submodule: `git submodule update --init`.
2. **APK** (JDK 21): `./gradlew :app:assembleOpenRelease`
   - Output: `app/build/outputs/apk/open/release/J2ME_Loader-1.9.1-open-release.apk`.
   - Without `keystore.properties`, the APK is signed with the debug key.
   - Build **release**: R8 keeps everything in a single dex (Dalvik's 64K method limit).

## What was replaced

| Upstream (API 21+) | This port |
|---|---|
| AndroidX | Support Library 25.4.0 (the last one with minSdk 9). Renamed with `tools/gingerbread/androidx2support.py` |
| Room | `appsdb/AppDatabase` (SQLiteOpenHelper, same schema and identity hash, so the database stays compatible) |
| LiveData / ViewModel | Rx subjects in `AppRepository`, singleton `AppListModel.get()` |
| Activity Result API | `compat/result/*` (synchronous results are posted to the Handler, as AndroidX does) |
| ListAdapter / DiffUtil.ItemCallback | `compat/recyclerview/*` |
| SAF (file picker) | nononsenseapps filepicker 4.2.1 |
| CameraX | `android.hardware.Camera` |
| ffmpeg (WAV IMA ADPCM) | `javax/microedition/media/ImaAdpcmWav` (+ test) |
| oboe (API 16) | `app/src/gingerbread/cpp/prefab/oboe`: subset of the oboe API implemented on OpenSL ES |
| ACRA, EdgeToEdge, signature check | removed |
| SwitchCompat / SwitchPreferenceCompat | AppCompatCheckBox / CheckBoxPreference (SwitchCompat 25.x needs `android.util.Property`, API 14, and crashes) |

## Dalvik pitfalls

- **R8 optimization** → `VerifyError` ("invalid aput-object"). Hence `-dontoptimize` in `proguard-rules.pro`.
- **Dalvik 2.3 cannot open a raw dex** (`dvmRawDexFileOpen` is a stub before 4.0: "unable to open DEX file", then `ClassNotFoundException` on the MIDlet class). `MicroLoader.loadMIDlet` wraps `converted.dex` as `classes.dex` in `code_cache/dex_src/<app>.jar`, like the `converted.jar` of 1.4.x. The optimized dex goes to `dex_opt/`.
- **32 MB heap, any jar size**: `dx` runs inside the app and needs well over 28 MB for a 400 KB jar of classes (Wolfenstein RPG: `OutOfMemoryError`). The dexer splits its output: `--batch-bytes=N` writes the current dex once N bytes of classes went in and starts a new one (`converted.dex`, `converted2.dex`, ...). The installer uses 64 KB batches: Wolfenstein RPG converts in 12 MB (5 dex files, +6% size). The floor is the largest single class. `MicroLoader` wraps every part in its own jar and gives them all to the `DexClassLoader` (`:`-separated path). The installer empties `.tmp` first, so parts of a failed install never mix with the next one. Test: `./gradlew :dexlib:testDebugUnitTest` (`BatchBytesTest`).
- **Newer interfaces on a class**: if a class implements a missing interface (e.g. `View.OnGenericMotionListener`, API 12), Dalvik refuses to link the **whole** class. `Canvas.ViewCallbacks` no longer implements it; a lambda guarded by `SDK_INT >= 12` replaces it.
- **Transparent in-game menu**: on 2.3 the AppCompat menu panel (a separate translucent window) draws no background (`panelBackground` is ignored), so the text lands straight on the game. The list itself gets a white background: `panelMenuListTheme` → `Theme.AppTheme.CompactMenu` → white `android:listViewStyle`.
- **`SparseIntArray.clone()` (API 14) and `removeAt()` (API 18)** crashed the key mapper. `KeyMapperActivity` uses a manual copy and `delete(keyAt(i))`.
- **Newer API calls**: guarded by `SDK_INT` (Dalvik resolves classes lazily). Lint NewApi works as a checklist, but it does not see inside libraries (SwitchCompat) nor every framework method (`SparseIntArray`).
- **Work folder shared with 1.4.x**: 1.4.x stores games as `converted.jar`. Upstream deleted any folder without `converted.dex`; `AppUtils` now leaves those folders alone.
- **No `screencap` on 2.3**: screenshots with `adb pull /dev/graphics/fb0` + `tools/gingerbread/fbshot.py`. No `input tap` and no `am force-stop`: navigate with the D-pad (`input keyevent`).

## Screen size presets

`ConfigActivity.fillScreenSizePresets` lists common J2ME phone screens in portrait and landscape (128x128 to 800x480, including 320x240, 400x240, 640x360), plus sizes derived from the device screen and the user's own presets.

Games built for landscape phones need a landscape size. Example: `DiamondRush320x240.jar` at the default 240x320 shows its own "not supported in landscape mode" message; set it to 320x240.

## Status

Verified on the Xperia Play:
- startup, work folder creation, app list;
- JAR install and conversion, including big jars (Wolfenstein RPG, 5 dex parts);
- per-app settings, screen size presets;
- games running at 320x240: Diamond Rush, Block Breaker Deluxe 1.5, Wolfenstein RPG; in-game menu.

Not checked in depth: key mapper (crash fixed), Xperia Play gamepad keys, sound (OpenSL ES, EAS/TSF), 3D (m3g, micro3d), camera, Bluetooth, backup/restore.

See [CHANGELOG-XPERIAPLAY.md](CHANGELOG-XPERIAPLAY.md) for the releases.

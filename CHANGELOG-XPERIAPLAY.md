# Changelog: J2ME Loader for Android 2.3 / Xperia Play

## v1.9.1-xperiaplay.2 (2026-12-20)

- **Big games install**: the converter (dx) used to run out of memory on jars with a few hundred KB of classes (Android 2.3 gives an app 32 MB). It now writes one dex file per 64 KB of classes and frees memory in between, so the memory it needs no longer grows with the size of the jar. Example: Wolfenstein RPG installs (5 dex parts) and runs.
- Apps split this way load from all their parts (`converted.dex`, `converted2.dex`, ...).
- A failed install no longer leaves files that could mix into the next one.

## v1.9.1-xperiaplay (2026-12-20)

First release: J2ME Loader 1.9.1 (upstream master 4c6da843) ported to Android 2.3 (API 10).

- Support Library 25.4 instead of AndroidX; Room, CameraX, ffmpeg, ACRA replaced or removed; native code built with NDK r15c, oboe replaced by an OpenSL ES subset.
- Games load on Dalvik 2.3 (dex wrapped in a jar).
- Game screen, in-game menu (white background) and key mapper fixed for 2.3.
- Screen size presets: common J2ME portrait and landscape sizes (320x240, 400x240, 640x360, ...).
- Apps converted by J2ME Loader 1.4.x are kept in the shared work folder.

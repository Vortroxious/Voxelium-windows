# Voxelium for Windows

A Minecraft: Java Edition launcher for Windows x64, with the same interface as Voxelium for Mac.
Written in Kotlin with Compose Multiplatform. Microsoft accounts only.

> Not affiliated with Mojang or Microsoft. Minecraft's files are downloaded from Mojang to your PC.

**Status:** in development (milestone W0, the scaffold). Nothing is released yet. See [docs/PLAN.md](docs/PLAN.md).

## Layout
- `core/`: the launcher core, copied from Voxelium for Android's `VoxeliumCore` (voxelium-android 9957f72). It is plain Kotlin/JVM, with JUnit tests.
- `app/`: the Compose Desktop app. `ui/design/` holds the theme, the 25 accents, the type scale, motion and components, all taken from the Mac app.
- `scripts/side-by-side/`: tools to capture a window and put two screenshots side by side.
- `docs/`: the plan, the engineering log and screenshots.

## Building
You need JDK 17 or later. The Gradle wrapper downloads Gradle itself.

Run the app (on Windows or, for UI work, on a Mac):

```bash
./gradlew :app:run
```

Run the tests:

```bash
./gradlew test
```

Build the Windows installer (`.exe`; it only builds on Windows):

```bash
./gradlew :app:packageExe
```

`VXW_UI_TAB=install` (or `play`, `accounts`, `settings`) opens the app on that page.

## Working on the Mac's SanDisk
The SanDisk is exFAT, which Gradle can't use, so the repo lives in an APFS disk image on it.
Mount it before working:

```bash
diskutil image attach --nobrowse --mountPoint /Volumes/SanDisk/VoxeliumWindows /Volumes/SanDisk/VoxeliumWindows.sparsebundle
```

Keep Gradle's caches on the SanDisk too:

```bash
export GRADLE_USER_HOME=/Volumes/SanDisk/VoxeliumWindows/.gradle-home
```

## Licence
GPL-3.0-or-later. Inter (the interface font) is under the SIL Open Font License; see `app/src/main/resources/font/Inter-LICENSE.txt`.

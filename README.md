# Voxelium for Windows

A Minecraft: Java Edition launcher for Windows x64, with the same interface as Voxelium for Mac.
Written in Kotlin with Compose Multiplatform. Microsoft accounts only.

> Not affiliated with Mojang or Microsoft. Minecraft's files are downloaded from Mojang to your PC.

**Status:** 1.0 is being released. Tested on a Windows PC: [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md). What's in it: [docs/RELEASE_NOTES_1.0.md](docs/RELEASE_NOTES_1.0.md).

## Download
From [Releases](https://github.com/Vortroxious/Voxelium-windows/releases): `Voxelium-Windows-<version>-x64.exe` (installer, no administrator rights needed) or `…-x64-portable.zip` (unzip and run `Voxelium.exe`). Windows 10 or 11, x64.

## Layout
- `core/`: the launcher core, copied from Voxelium for Android's `VoxeliumCore` (voxelium-android 9957f72). It is plain Kotlin/JVM, with JUnit tests.
- `app/`: the Compose Desktop app. `ui/design/` holds the theme, the 25 accents, the type scale, motion and components, all taken from the Mac app.
- `packaging/`: the portable test build's launchers and the licence texts for `THIRD_PARTY_NOTICES.txt`.
- `scripts/`: `windows-portable.sh` (a portable test build, made on any OS) and side-by-side screenshot tools.
- `docs/`: the plan, the engineering log, the compatibility table, release notes and the release checklist.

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

Build the Windows installer (`.exe`; it only builds on Windows; releases are built by the **Windows** GitHub Actions workflow, see [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md)):

```bash
./gradlew :app:packageReleaseExe
```

The built-in CurseForge API key comes from the `CURSEFORGE_API_KEY` environment variable or the git-ignored `Config/curseforge.key`. It is never committed or printed; without it, players enter their own key.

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

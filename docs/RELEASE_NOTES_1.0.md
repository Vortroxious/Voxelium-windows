# Voxelium for Windows 1.0

**The first release of Voxelium for Windows: a Minecraft: Java Edition launcher with the same interface as Voxelium for Mac.**

> Not affiliated with Mojang, Microsoft, Modrinth, CurseForge, the Forge or NeoForge projects. You need Windows 10 or 11 (x64) and a Microsoft account that owns Minecraft: Java Edition.

## Download
- **`Voxelium-Windows-1.0-x64.exe`**: the installer. It installs for your Windows account only (no administrator rights) and adds Voxelium to the Start menu and the desktop.
- **`Voxelium-Windows-1.0-x64-portable.zip`**: the same app as a folder. Unzip it anywhere and run `Voxelium.exe`; nothing is installed.

Both bring their own Java for the launcher. Voxelium downloads the Java each Minecraft version needs by itself.

Windows may warn that the installer is from an unknown publisher, because it isn't code-signed. Choose **More info → Run anyway** if you trust this download; each file's SHA-256 is in its `.sha256` file.

## What's in it
- **Sign in with Microsoft** in a small private Edge window that asks which account to use and closes by itself. Voxelium never sees your password; the sign-in is kept encrypted for your Windows account.
- **Install** any Minecraft release or snapshot, with Fabric, Quilt, Forge or NeoForge, from one sheet.
- **Play:** your last played version on a big card, your other versions below it.
- **Each version's page:** mods, resource packs, shader packs, worlds and settings.
  - Browse and install from **Modrinth** and **CurseForge**, with their dependencies, and check for updates.
  - Turn mods on and off, import files, and right-click to show them in File Explorer or remove them.
  - Import worlds from a folder or a `.zip`, and save a world as a `.zip`.
  - Java arguments, verify and repair, and the game folder.
- **Modpacks** from Modrinth, or import a `.mrpack`.
- **Shaders:** Iris and Oculus with any shader pack. Windows' own graphics driver runs them; no translation layer is needed.
- **Old versions:** releases before 1.13 run with their own LWJGL 2 natives.
- **Settings:** 25 accent colours, an Animations switch (Windows' Animation effects setting is followed too), Diagnostics, Logs, and About with an update check.
- **Updates:** Voxelium asks GitHub once a day for a newer Windows release and shows it on Play. Nothing is downloaded or installed by itself.

## Tested
On a PC with an NVIDIA GeForce RTX 5070 Ti, with the W3 test build `7f5a7ea6` (the same launcher code as this release, before the update check and packaging were added). Reported by the player, who ran each one:
- Sign in, and still signed in after a restart.
- Vanilla 1.21.11.
- Fabric 1.21.11 with Sodium and Iris, with BSL and Complementary Reimagined: smooth.
- NeoForge 1.21.1 and Forge 1.20.1.
- 1.12.2 and 1.8.9.
- Stopping the game from Voxelium.

The installer itself was built by GitHub Actions on Windows; see each file's `.info`.

## Known limits
- The installer and `Voxelium.exe` aren't code-signed, so Windows SmartScreen may warn on first run.
- No CurseForge modpacks yet.
- Mod update checks use Modrinth only. Files installed from CurseForge are checked only if Modrinth has the same file.
- Windows on ARM isn't supported yet.

## Licence
Voxelium is free software under the GNU GPL v3.0. The libraries and font it bundles are listed, with their licences, in `THIRD_PARTY_NOTICES.txt` (also in Settings → About → Third-party licences).

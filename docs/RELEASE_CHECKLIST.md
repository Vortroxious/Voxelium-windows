# Release checklist (Voxelium for Windows)

✅ done · 👤 for the maintainer (on GitHub or the PC; never done by Claude)

## Every release
1. `voxelium.version` in `gradle.properties` is the new version, and `docs/RELEASE_NOTES_<version>.md` exists.
2. `./gradlew test` passes, and `./gradlew :app:createReleaseDistributable` builds and starts (on a Mac it makes a `.app` with the same trimmed Java runtime as the installer).
3. Commit, then tag `v<version>` (for example `v1.0`).
4. 👤 Push `main` and the tag. The **Windows** workflow then:
   - runs the tests on Windows (including the sign-in window against headless Edge);
   - checks the tag matches `voxelium.version`;
   - builds `Voxelium-Windows-<version>-x64.exe` and `…-x64-portable.zip`, each with a `.sha256` and an `.info` (version, commit, build time, whether the CurseForge key is built in, Java runtime), plus `THIRD_PARTY_NOTICES.txt`;
   - makes a **draft** GitHub Release with those files and the release notes.
5. 👤 Install the `.exe` on the PC. In Settings → About, check the version and that the **Build** matches the release commit. Sign in and start one version.
6. 👤 Publish the draft release on GitHub. The update check then offers it to older versions.

What a release must not contain: signing certificates, account tokens, the pairing file or any other secret. The only built-in key is the CurseForge API key, as the maintainer agreed (the same as Voxelium for iOS); it comes from the repository secret and is in no tracked file.

## One-time setup (before 1.0)
1. 👤 Create the GitHub repository **Vortroxious/Voxelium-windows** (public, empty: no README, licence or .gitignore). The update check reads this repository's releases.
2. 👤 In the repository: Settings → Secrets and variables → Actions → New repository secret, named `CURSEFORGE_API_KEY`, with the key from `Config/curseforge.key` (open the file yourself and paste it; it is never printed or committed).
3. 👤 Add the remote and push:
   ```bash
   git -C /Volumes/SanDisk/VoxeliumWindows remote add origin https://github.com/Vortroxious/Voxelium-windows.git
   ```
   ```bash
   git -C /Volumes/SanDisk/VoxeliumWindows push -u origin main
   ```

# Release checklist (Voxelium for Windows 1.0)

Status as of 2026-12-07.
- ✅ W3 on the PC (RTX 5070 Ti, test build `7f5a7ea6`): sign-in, vanilla 1.21.11, Fabric + Sodium + Iris with BSL and Complementary, NeoForge 1.21.1, Forge 1.20.1, 1.12.2, 1.8.9, stopping the game. Reported by the maintainer; logs not checked. See [COMPATIBILITY.md](COMPATIBILITY.md).
- ✅ Version 1.0 (installer version 1.0.0), the update check against Vortroxious/Voxelium-windows, the built-in CurseForge key from `CURSEFORGE_API_KEY` or `Config/curseforge.key`, `THIRD_PARTY_NOTICES.txt`, the bundled runtime's modules, the release workflow. Release notes: [RELEASE_NOTES_1.0.md](RELEASE_NOTES_1.0.md).
- ✅ On the Mac: 180 tests pass; the packaged app starts on its trimmed runtime; its update check reaches GitHub (no release yet).
- ✅ Committed and tagged `v1.0`.
- 👤 One-time setup above (repository, secret, remote).
- 👤 Push `main` and `v1.0`; check the workflow run, then install the `.exe` from the draft release on the PC (step 5) and publish it (step 6).
- Not checked yet: the `.exe` installer itself, which only builds on Windows; the Windows integration items in COMPATIBILITY.md.

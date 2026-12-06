# Voxelium for Windows: plan

## Context
Voxelium for Mac (`/Volumes/SanDisk/MinecraftLauncher`, SwiftUI) now has a finished UI, adapted from Voxelium for iOS 2.5 with Mac motion and polish. The user wants a Windows version whose UI is **as close as possible to the Mac app**.

The user's decisions:
- **Stack:** Kotlin + Compose Multiplatform (desktop).
- **Testing:** the user's real Windows x64 PC.
- **Location:** a new repo at `/Volumes/SanDisk/VoxeliumWindows`.

Windows has real OpenGL 4.6 drivers, so this version needs **no graphics translation layer**. Mojang's own LWJGL/GLFW/WGL natives run vanilla, Sodium and Iris shaders directly. It is mostly a launcher-and-UI port.

## What gets reused
- **Core:** the Android app's `VoxeliumCore` (`/Users/raffasya/voxelium-android/VoxeliumCore`), about 56 files.
  - It is plain Kotlin/JVM with no Android dependencies: kotlinx.serialization, coroutines, OkHttp.
  - It already ports the Swift core: manifest, rules, downloads, hashes, Microsoft auth chain, Fabric/Quilt/Forge/NeoForge, Modrinth, CurseForge, .mrpack, content, worlds, settings, update check.
  - Copy it into the new repo the way the Mac copied from iOS. Each file gets a header naming its source commit.
  - Leave out `controls/ControlLayout.kt`, and don't expose `OfflineIdentity`: Microsoft accounts only, as on the Mac.
- **Ported from the Mac's Swift `LauncherCore`** (Mac-only additions the Kotlin core lacks), all under `Sources/LauncherCore/` on the SanDisk:
  - `Launch/GameProcess.swift` (`GameCommandBuilder` argument order, environment clean-up, the last 400 lines, stop)
  - `Launch/GameLauncher.swift` (resolve → plan → Java → Forge processors once → start)
  - `Runtime/JavaDownloads.swift` and `RuntimeCatalog.swift`: Temurin 8/17/21/25 with `os=windows&arch=x64`, `.zip`, SHA-256, `bin\javaw.exe`
  - `Launch/JVMArguments.swift`, `Launch/ForgeProcessors.swift` (child `java` processes)
  - `Content/ModCheck.swift`, `Content/ScreenshotFinder.swift`, `Logging/Log4jLines.swift`
- **Design and behaviour spec:** the Mac UI in `Sources/VoxeliumMac/`. Tokens are taken from it exactly:
  - colours: `Design/VoxeliumTheme.swift`; the 25 accents and palette mixing: `Design/Accent.swift`
  - radii 6/10/14/18/22; buttons 52/46; chips 36; round play 44; page margin 32; content max 720
  - motion: `Design/Motion.swift`; toasts: `Design/Toast.swift`; skeletons: `Design/Skeleton.swift`; backdrop: `Play/HeroBackdrop.swift`
  - reference screenshots: `docs/screenshots/side-by-side-*.jpg`

## Windows-specific core changes
- **Rules:** `osName = "windows"`, arch `x86_64`/`x64` aliases.
- **Natives:** `natives-windows` classifier jars (1.19+). Also the **legacy `natives` map**, extracted to a per-launch natives folder plus `-Djava.library.path`, for pre-1.19 versions. Neither the Mac nor Android core has this.
- **Classpath separator:** `;` via `File.pathSeparator`. Use `javaw.exe`, so no console window opens.
- **Paths:**
  - Data root `%LOCALAPPDATA%\Voxelium`, with the same layout as the Mac (`minecraft/`, `runtimes/`, `logs/`, `config/settings.json`).
  - `AppPaths` checks must handle drive letters and `\`, and stay inside the 260-character limit (Java long-path aware; keep instance names short).
- **Secrets:** account tokens and the player's own CurseForge key go in a DPAPI-encrypted file (JNA `Crypt32Util.cryptProtectData`). This replaces the Keychain.
- **Built-in CurseForge key:** from the git-ignored `Config/curseforge.key` at build time, into a resource. It never goes in git or logs.
- **Stopping the game:** `Process.destroy()`, then `destroyForcibly()` after a grace period.
- **Logs:** the core logger writes `logs/launcher.log` (there is no `os.Logger` on Windows).

## UI: matching the Mac
- **Window:**
  - Undecorated Compose window with a custom 40 px title bar showing "Voxelium", like the Mac's unified toolbar. It is draggable, and has Windows minimise/maximise/close buttons on the right (Windows convention, instead of traffic lights).
  - Snap layouts on hover of maximise, if feasible.
  - Mica backdrop through `DwmSetWindowAttribute` via JNA, falling back to the solid background colour.
  - Minimum size 760×560.
- **Sidebar:** the same four items, icons, sizes (170–240 wide) and spacing. The selection pill slides with a spring. The Voxelium mark and name sit at the bottom.
  - Icons are Material Symbols chosen to match the SF Symbols: `play_arrow`, `download`, `account_circle`, `settings`.
- **Font:** bundle **Inter** (OFL) as the closest open match to SF Pro, with the Mac type scale mapped to sp sizes. Segoe UI Variable is the fallback.
- **Pages, one to one with the Mac** (same layout, copy and states):
  - **Play:** account pill; banners; LastPlayedCard with chips, LaunchButton and "…"; installed rows; empty state; footer; HeroBackdrop with blur, gradient and a 24 s Ken Burns zoom.
  - **Install:** search, Releases/Snapshots chips, skeleton rows, InstallVersionSheet with loader tiles, build menu and Install.
  - **Accounts:** Play as; Microsoft card; sign-in steps; sign-out confirmation.
  - **Settings:** Game, Appearance (25 swatches + Animations switch), Renderer, Diagnostics (PC, GPU and OpenGL version, Java runtimes, data folder), Logs (chips, Refresh, Save/Share), About.
    - Renderer shows "Native OpenGL (your graphics driver)" as the only choice, and explains that no layer is needed on Windows.
  - **Version page:** chip tabs; ContentPane (Modrinth/CurseForge/Import tiles, shaders toggle, updates, toggle rows, right-click menu); WorldsPane; VersionSettingsPane.
  - **Browse:** Modrinth, CurseForge (key view or search, project), Modpacks (detail, .mrpack import).
  - **Game-ended sheet** and **toasts** (3.5 s, timer bar, pause on hover).
- **Components:** port `Design/Components.swift` one to one as composables: `PageHeader`, `SectionLabel`, `LoaderBadge`, `InfoChip`, `ToggleChip`, `RowCard`, `PickRow`, `Banner`, `RoundPlayButton`, `PrimaryButton`, `OutlineButton`, `SettingRow` and its variants, `VoxeliumMark`, skeletons, `HitRow`, `FadingIcon`, `LaunchButton`.
- **Motion:** the same tokens.
  - hover 180 ms, content 250, page 200, layout spring (response 0.45, damping 0.85), toast bouncy 350, stagger 40 ms capped at 10.
  - The same hover lift (2 px plus shadow), press scales (0.97/0.92/0.9/0.98) and shake keyframes.
  - The Animations switch combines with Windows' "Animation effects" setting (`SPI_GETCLIENTAREAANIMATION` via JNA), as the Mac combines with Reduce Motion.
- **Keyboard and menu equivalents:**
  - Ctrl+1–4 for pages, Ctrl+R to refresh, Ctrl+. to stop Minecraft.
  - Right-click menus say "Show in File Explorer" in place of "Show in Finder".
  - The world share sheet becomes "Save as .zip…" (a file picker).
- **Sign-in:** the Mac's default flow, Live web sign-in, which redirects to `login.live.com/oauth20_desktop.srf`. The redirect is caught in an embedded browser window (WebView2 via a small JNA/JCEF wrapper; the library is chosen after checking current options). The fallback is the `vxl`-style "paste the final address" box. The device-code flow is kept when a client ID file is present, as on the Mac.

## Repo layout (`/Volumes/SanDisk/VoxeliumWindows`)
- `core/`: the copied Kotlin core plus the Windows additions, with JUnit tests (the Android tests plus Windows cases).
- `app/`: the Compose Desktop app, with `ui/design/` (theme, accent, motion, components) and `ui/{play,install,accounts,settings,version,browse}`.
- `scripts/`: run on Mac, side-by-side screenshots, Windows build.
- `docs/`: PLAN.md, ENGINEERING_LOG.md, KNOWN_ISSUES.md, screenshots.
- `.github/workflows/windows.yml`: builds and tests on `windows-latest` and uploads the .exe installer and portable zip as artifacts. The user pushes; nothing is pushed by Claude.
- Gradle and JDK caches go on the SanDisk (`GRADLE_USER_HOME`), because the internal disk is nearly full.

## Milestones (one commit per working step; the user asks for commits as before; never push)
- **W0: scaffold.**
  - Check current stable versions online: Kotlin, Compose Multiplatform, Gradle, JNA, OkHttp, Temurin.
  - Create the Gradle project, copy the core, set up the design tokens and an empty window with the sidebar.
  - Runs on the Mac with `./gradlew :app:run`.
- **W1: core parity.**
  - Port the Mac-only core files; add the Windows rules, legacy natives, `;`, `javaw.exe`, DPAPI store and paths.
  - Tests pass on the Mac and on the Windows CI runner.
- **W2: UI parity.**
  - All pages, components and motion.
  - Side-by-side screenshots of Mac vs Windows app (the Compose app run on the Mac and on the PC) for Play, Install, Accounts, Settings, the version page and Browse, in light and dark.
- **W3: on the PC.**
  - Sign in. Run vanilla 1.21.11; Fabric + Sodium + Iris with BSL and Complementary; NeoForge 1.21.1; Forge 1.20.1; a pre-1.13 version (legacy natives).
  - Results recorded in docs/COMPATIBILITY.md.
- **W4: release as an .exe.**
  - **Main download: `Voxelium-Windows-<ver>-x64.exe`**, an installer built with jpackage (Compose `TargetFormat.Exe`). It bundles its own Java for the launcher, installs per user with no admin rights, and adds Start menu and desktop shortcuts. Its `.ico` is made from the iOS/Mac icon.
  - **Also a portable zip:** `Voxelium-Windows-<ver>-x64-portable.zip`, a folder with `Voxelium.exe` that runs without installing.
  - Release checklist and notes in the iOS layout: the `.exe`, the zip, a `.sha256` and `.info` for each, and THIRD_PARTY_NOTICES.

## Risks
- **The .exe builds only on Windows** (jpackage plus WiX). It comes from the CI runner or the user's PC. An unsigned .exe gets a SmartScreen warning; code signing would need a certificate the user buys.
- **The embedded sign-in browser:** WebView2 from Java is not built in. If the wrapper is too heavy, use the paste-the-address fallback first.
- **The update check:** it shares the `Vortroxious/Voxelium-launcher` releases with iOS and Mac. Windows needs its own repo, or tag prefixes, so it doesn't offer an iOS release. To be decided with the user before W4.
- **Exact visual parity:** Compose has no SwiftUI materials; vibrancy is emulated with blur plus translucent surfaces. Fonts differ slightly (Inter vs SF Pro).
- **GPU drivers:** shader-pack behaviour depends on the PC's GPU vendor (Intel, AMD or NVIDIA); record it in the compatibility table.

## Verification
- `./gradlew test` (the core and Windows cases) on the Mac and in Windows CI.
- `./gradlew :app:run` on the Mac for UI work.
- A side-by-side script screenshots the Compose app and Voxelium for Mac on the same page and size, and the images are compared page by page.
- On the user's PC: run the .exe installer, sign in, run the W3 matrix, read `%LOCALAPPDATA%\Voxelium\logs`, and confirm the installed build number before reporting results.

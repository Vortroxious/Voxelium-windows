# Voxelium for Windows: engineering log

## 2026-12-06: W0, the scaffold
- **Versions** (latest stable, checked online): Kotlin 2.5.0, Compose Multiplatform 1.13.0, Gradle 9.9.3, JNA 5.19.1, OkHttp 5.5.1, kotlinx-serialization 1.13.0, coroutines 1.11.0. The JVM target is 17.
- **Core:** copied from voxelium-android 9957f72 (`VoxeliumCore`), leaving out `controls/`. Each file's header names its source. `OfflineIdentity` stays in the core but the UI won't offer offline play. On the Mac: 121 tests run, 1 skipped (network), 0 failures.
- **Where the repo lives:** the SanDisk is exFAT, and Gradle failed there ("Failed to create class directory"). The repo is in an APFS sparsebundle on the SanDisk (`VoxeliumWindows.sparsebundle`), mounted with `diskutil image attach`; `hdiutil attach -mountpoint` gave "Permission denied". Gradle's caches (`.gradle-home/`) are inside the image and git-ignored.
- **Design tokens** come exactly from the Mac's `Sources/VoxeliumMac/Design`: colours, the 25 accents and their light/dark mixing, radii 6/10/14/18/22, page margin 32, content width 720, and the motion timings (hover 180 ms, content 250, page 200, layout spring response 0.45 / damping 0.85, toast 350, stagger 40 ms up to 10 items).
- **Font:** Inter 4.1 (OFL) stands in for SF Pro, at the Mac's point sizes in sp.
- **Window chrome, a change from the plan:** the plan said an undecorated window with a custom title bar. W0 keeps the native Windows title bar and colours it through DWM (`DWMWA_CAPTION_COLOR`, `DWMWA_TEXT_COLOR`, dark mode and rounded corners) to match the Mac's toolbar. That keeps Windows' snap layouts, resize edges and shadow, which a custom title bar would have to rebuild. Revisit in W2 if it looks too different.
- **Animations** follow the app's Animations switch and Windows' "Animation effects" setting (`SPI_GETCLIENTAREAANIMATION`), as the Mac follows Reduce Motion.
- **Sidebar:** 215 dp wide, solid `#3A3E41` in dark mode (the Mac's sidebar is a vibrancy material; Windows gets a solid colour).
- **Checked:** the Play page run on the Mac next to the Mac app (`docs/screenshots/w0-play-vs-mac.png`). The layout, sizes and colours match. On a Mac the Compose window's title bar stays light; on Windows DWM colours it.

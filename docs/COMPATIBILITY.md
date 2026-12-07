# Voxelium for Windows: compatibility

What has been tried on a real Windows PC, with which build. Nothing here is filled in from
expectations.

**Result:** works · works with problems (described) · doesn't work (described) · not tested yet.
**Reported** means the player ran it and told us the result; its logs weren't checked.

W3 (2026-12-07): the player ran the whole matrix on build `7f5a7ea6` and reported that every test
works and runs smoothly. The logs weren't brought back, so none of this is confirmed from logs.

## The PC

| | |
|---|---|
| Windows | not recorded (x64) |
| CPU | not recorded yet |
| Graphics card and driver | NVIDIA GeForce RTX 5070 Ti (driver not recorded yet) |
| Voxelium build (Settings → About) | `7f5a7ea6, 2026-12-07 12:03 UTC` (portable test build) |

## Sign-in and launching

| # | Test | Result | Notes |
|---|------|--------|-------|
| 1 | Sign in with Microsoft (private Edge sign-in window) | works (reported) | Builds before `57a11fe` kept loading after the password; before `7f5a7ea` Edge picked the Windows account. Both fixed. |
| 2 | Sign-in kept after a restart (DPAPI) | works (reported) | |
| 3 | Vanilla 1.21.11 | works (reported) | |
| 4 | Fabric 1.21.11 + Sodium + Iris | works (reported) | |
| 5 | … with BSL Shaders | works (reported) | Smooth on the RTX 5070 Ti; FPS not measured |
| 6 | … with Complementary Reimagined | works (reported) | Smooth on the RTX 5070 Ti; FPS not measured |
| 7 | NeoForge 1.21.1 | works (reported) | |
| 8 | Forge 1.20.1 | works (reported) | |
| 9 | 1.12.2 (legacy natives, LWJGL 2) | works (reported) | |
| 10 | 1.8.9 (legacy natives, LWJGL 2) | works (reported) | |
| 11 | Stop the game (Ctrl+. / Stop Minecraft) | works (reported) | |

## Windows integration

Not reported separately in W3; to check during W4.

| Test | Result | Notes |
|------|--------|-------|
| Title bar follows dark/light mode | not tested yet | |
| Minimise, maximise, snap layouts, resize | not tested yet | |
| Windows' Animation effects switch stops Voxelium's animations | not tested yet | |
| Show in File Explorer (mod, world, game logs) | not tested yet | |
| Open dialog: import a mod `.jar` | not tested yet | |
| Save dialog: world → Save as .zip… | not tested yet | |
| Import a world from a `.zip` | not tested yet | |
| Modpack install (Modrinth) | not tested yet | |
| CurseForge browse | not tested yet | Test builds have no built-in key |

How to run these: `docs/W3_TESTING.md`.

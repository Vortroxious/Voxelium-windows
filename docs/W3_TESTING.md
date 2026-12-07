# W3: testing Voxelium for Windows on the PC

This is the first time Voxelium for Windows runs on Windows. The aim is to find what breaks, so
"it didn't work" is a useful result too: write down what happened and keep the logs.

## 1. Start it

1. Copy the `Voxelium-Windows-W3` folder from the SanDisk to the PC, for example to the Desktop.
   (Running it straight from the SanDisk works too, but is slower.)
2. Open `Voxelium-Windows-W3\Voxelium` and double-click **`Voxelium.bat`**.
   - Nothing is installed. Java for the launcher is in the `runtime` folder; Voxelium downloads
     the Java each Minecraft version needs by itself.
   - If no window appears within about 20 seconds, double-click **`Voxelium (with console).bat`**
     instead. It shows what went wrong; take a photo or copy the text.
3. Go to **Settings → About** and write down the **Build** line (for example
   `1a2b3c4d, 2026-12-07 11:29 UTC`). Every result below belongs to that build.

Your data goes to `%LOCALAPPDATA%\Voxelium` (paste that into File Explorer's address bar):
`minecraft\` (games), `runtimes\` (Java), `logs\`, `config\`. Deleting the Voxelium folder there
resets everything.

## 2. The tests

Do them in this order; each builds on the one before. Write each result in the table in
`results\COMPATIBILITY.md` on the SanDisk (or just in a text file): **works**, **works with problems** (say which),
or **doesn't work** (say what you saw).

| # | Test | How |
|---|------|-----|
| 1 | **Sign in** | Accounts → Sign in with Microsoft. Microsoft's page opens in a small private Edge window, asking which account: type the email of the account that owns Java Edition and sign in. The window closes by itself and your Minecraft name appears. Nothing to copy or paste. |
| 2 | **Sign-in is kept** | Close Voxelium, start it again. You should still be signed in (the sign-in is stored encrypted with Windows' DPAPI). |
| 3 | **Vanilla 1.21.11** | Install → 1.21.11 → Install. Then Play. Make a new world, walk around for a minute, Save and Quit. |
| 4 | **Fabric + Sodium + Iris** | Install → 1.21.11 → Fabric → Install. Open the version (click its row on Play) → Mods → Modrinth → install **Sodium** and **Iris** (dependencies are added for you). Play: the video settings should show Sodium's pages. |
| 5 | **Shaders: BSL** | On the Fabric version → Shader packs → Modrinth → install **BSL Shaders**. In game: Options → Video Settings → Shader Packs → BSL. Note the FPS (F3) and anything that looks wrong. |
| 6 | **Shaders: Complementary** | The same with **Complementary Shaders - Reimagined** (and Unbound if you like). |
| 7 | **NeoForge 1.21.1** | Install → 1.21.1 → NeoForge → Install. Play to the title screen and into a world. The first start runs NeoForge's installer steps and takes a while. |
| 8 | **Forge 1.20.1** | Install → 1.20.1 → Forge → Install. Play into a world. |
| 9 | **Old version: 1.12.2** | Install → 1.12.2 → Install → Play into a world. This uses the old way of shipping natives (LWJGL 2), new in this port. |
| 10 | **Old version: 1.8.9** | The same with 1.8.9. |
| 11 | **Stop the game** | While a game is running: Ctrl+. (or the Stop button). The game should close and the game-ended sheet appear. |

Also note, in passing:

- **Window:** the title bar is Windows' own. Does it turn dark in dark mode? Do minimise, maximise,
  snap layouts (hover maximise), close, dragging and resizing work?
- **Animations:** turn off Windows' *Settings → Accessibility → Visual effects → Animation effects*;
  Voxelium's slides and fades should stop too.
- **File Explorer:** right-click a mod or a world → Show in File Explorer; after a game ends, Show the
  logs in File Explorer. Each should open the right folder with the file selected.
- **Open/Save dialogs:** Mods → Import file (pick a `.jar`); Worlds → Save as .zip… (then check the zip
  opens and has the world inside); Worlds → Import a world (pick that zip back).
- **Modpacks:** Install → Modpacks → pick a small one (for example *Fabulously Optimized*) → Install → Play.
- **CurseForge:** Mods → CurseForge. If it asks for an API key, that's expected for this test build
  (the built-in key comes with release builds); skip it or use your own key from console.curseforge.com.

## 3. Bring the results back

1. Close Voxelium.
2. Copy the whole `%LOCALAPPDATA%\Voxelium\logs` folder to the SanDisk, into
   `Voxelium-Windows-W3\results\logs`.
3. Put your notes (and any screenshots: Win+Shift+S) in `Voxelium-Windows-W3\results`.
4. Also note your PC's graphics card and driver version (Settings → Diagnostics in Voxelium shows
   the GPU, or Task Manager → Performance → GPU).

The logs don't contain your password or your sign-in token: Voxelium replaces the token with
`<hidden>` in `launcher.log` and in the game logs. Don't copy anything from `config\` (that's
where the encrypted sign-in lives).

## Building it yourself instead (optional)

With JDK 17 or newer installed and the repository on the PC:

```
gradlew.bat :app:run
```

runs it from source, and `gradlew.bat :app:packageReleaseExe` builds the `.exe` installer (W4).

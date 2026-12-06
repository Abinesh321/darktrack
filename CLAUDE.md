# Darktrack: developer notes

Notes for anyone (human or AI assistant) who wants to modify this mod. For the file-by-file map and flowchart, see [ARCHITECTURE.md](ARCHITECTURE.md).

## What it is

Darktrack is a **client-side Fabric mod** for Minecraft **26.2** that controls the Spotify desktop app from inside the game and shows what is playing.

- Media keys: play/pause (F7), next (F8), previous (F6), volume down (`[`), volume up (`]`), mute (`\`)
- Player screen (F9): cover, title, artist, album, a seekable track, and Prev / Play-Pause / Next icons
- Song HUD (top-right): note icon, song name, progress track, times, key indicators. F10 toggles it
- A music icon button on the pause menu, placed next to Mod Menu's button when Mod Menu is installed

It is **Windows only** and needs the **Spotify desktop app**. It uses no Spotify account, login, or API, and sends nothing over the internet.

## How it works (short version)

1. **Sending commands:** `MediaKeys` presses Windows media keys with JNA (`keybd_event`). Spotify reacts to them even in the background.
2. **Reading what is playing:** `MediaSession` starts one hidden Windows PowerShell process that reads the Windows media session (the same data the Windows volume flyout shows). It prints one tab-separated line about every 300 ms: status, position, length, title, artist, album, cover version. It also saves the cover as a PNG in a temp file when the song changes.
3. **Smooth position:** `MediaSession` does not trust each number. It predicts the position from the clock and only jumps for real seeks.
4. **Seeking:** `MediaSession.seekTo` runs a short one-off PowerShell command (`TryChangePlaybackPositionAsync`). It moves the local position first and ignores Windows' old numbers for 2.5 s so the bar does not snap back.
5. **Drawing:** `SongHud` (a HUD element) and `PlayerScreen` (a screen) only read from `MediaSession` and draw. They never block on I/O.
6. `NowPlaying` (reads Spotify's window title with JNA) is still used by `SongHud` for the song name and play/pause state.

## Build and run

- JDK **25** is required (Fabric Loom needs it). In VS Code, use the **Gradle panel** (Tasks, fabric, `runClient`; Tasks, build, `build`). A plain terminal may pick up an older Java and fail with "requires JVM runtime version 25".
- Versions live in `gradle.properties` (`minecraft_version`, `loader_version`, `loom_version`, `fabric_api_version`).
- The built jar is `build/libs/darktrack-<version>.jar` (not the `-sources` one).
- Testing in `runClient`: put Spotify's desktop app in play mode first. Mod Menu is optional; to test the pause-menu button next to it, drop the Mod Menu jar in `run/mods`.
- The "Failed to retrieve profile key pair" (401) error in the dev console is harmless (the dev game is not signed in).

## Things we learned about the 26.x API

Minecraft 26.x uses Mojang names, and many methods were renamed. These are the ones that caught us out; check them first if something does not compile.

- Open a screen with `client.gui.setScreen(...)`. There is no `client.screen` field.
- Fabric `Screens.getWidgets(screen)` replaced `getButtons`. Add widgets to existing screens with `ScreenEvents.AFTER_INIT`.
- Drawing uses `GuiGraphicsExtractor` (`fill`, `text`, `blit`). Screens override `extractBackground` / `extractRenderState` instead of `render`.
- HUD elements are registered with `HudElementRegistry.attachElementBefore(...)`.
- `StringWidget` has no `alignCenter()`. Measure with `font.width(...)` and position it yourself.
- Textures that are shown as GUI sprites must live under `assets/<modid>/textures/gui/sprites/`.
- `AbstractSliderButton` is used for the seek track so we do not have to override mouse methods (their signatures changed in recent versions). The slider is made invisible with `setAlpha(0)` and the track is drawn by hand. The same trick is used for the icon buttons.
- Fabric API removed or renamed other APIs between 26.1 and 26.2. Fabric's docs have a version picker; use the **26.2** pages.

## Where to change things

| I want to... | Look at |
|---|---|
| Change a default key | `DarktrackClient.java` (the `register(...)` lines) |
| Change key names in the Controls menu | `assets/darktrack/lang/en_us.json` |
| Change the HUD look or position | `SongHud.java` (`render`, `TIME_SCALE`, colors) |
| Change the player card (size, transparency, icon size) | `PlayerScreen.java` (constants at the top) |
| Change how the pause-menu button is placed | `DarktrackClient.java` (`ScreenEvents.AFTER_INIT` block) |
| Change what the helper reads or how often | `MediaSession.java` (`READ_SCRIPT`, the sleep at the end) |
| Add support for another music player | `MediaSession.java` (the `-like '*Spotify*'` filters) and `NowPlaying.java` |

## Known limits and ideas

- Windows only (media keys and the media session are Windows APIs).
- Only Spotify is read. Other players would need the `Spotify` filter in the helper changed.
- The HUD still uses the window title for the song name. It could be switched to `MediaSession` (title and artist) so both screens agree.
- `MusicScreen.java` is the old widget and is no longer used. It can be deleted.
- Volume and mute change the **Windows system volume**, not just Spotify's.
- Lyrics are not implemented. They would need an online service, so they would have to be optional and clearly disclosed to players.

## Assets and licensing

- `src/main/resources/assets/darktrack/textures/gui/sprites/music_icon.png` is a **test placeholder**. Replace it with an original drawing before publishing.
- Modrinth's content rules ask for honest disclosure of generative AI use and forbid AI-generated icons and gallery images. Check the current rules before uploading a new version.

## About how this was made

Darktrack was built by a beginner learning Java and Fabric, with **substantial help from an AI assistant (Claude)** for writing code, explaining it, and debugging. The features were chosen, tested, and debugged in the game by the maintainer, and the project setup, Git history, and releases are theirs. Contributions with or without AI help are welcome. Please test in `runClient` and keep the AI disclosure honest.

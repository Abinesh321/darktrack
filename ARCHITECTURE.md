# Darktrack: architecture

A map of the project: which file does what, and how the data flows. See [CLAUDE.md](CLAUDE.md) for build notes and API gotchas.

## Data flow

```mermaid
flowchart TD
    subgraph WIN["Windows"]
        SP["Spotify desktop app"]
        SMTC["Windows media session"]
        KEYS["Media keys"]
        TITLE["Spotify window title"]
    end

    subgraph HELPER["Hidden PowerShell helper"]
        READ["Read loop: status, position, length, title, artist, album, cover"]
        SEEK["One-off seek command"]
    end

    SP --> SMTC
    SP --> TITLE
    SMTC --> READ

    READ -->|"text lines"| MS["MediaSession.java"]
    READ -->|"cover PNG in temp folder"| CT["CoverTexture.java"]
    MS -->|"seekTo"| SEEK
    SEEK --> SMTC

    TITLE --> NP["NowPlaying.java"]
    MK["MediaKeys.java"] --> KEYS
    KEYS --> SP

    MS --> PS["PlayerScreen.java"]
    MS --> HUD["SongHud.java"]
    CT --> PS
    NP --> HUD

    DC["DarktrackClient.java"] -->|"key presses"| MK
    DC -->|"opens (F9, pause button)"| PS
    DC -->|"registers and toggles (F10)"| HUD
    PS -->|"button clicks"| MK
```

## What happens when you press a key

```mermaid
sequenceDiagram
    participant P as Player
    participant D as DarktrackClient
    participant K as MediaKeys
    participant S as Spotify

    P->>D: presses F8 (next)
    D->>K: press(NEXT)
    K->>S: Windows media key
    D->>D: flash the HUD icon
    Note over S: song changes
    S-->>D: (helper reports the new song within about a second)
```

## Files and their jobs

### Shared code (`src/main/java/hippo/darktrack/`)

| File | Job |
|---|---|
| `Darktrack.java` | The template's main entrypoint. Mostly empty. |
| `MediaKeys.java` | Presses Windows media keys (play/pause, next, previous, volume, mute) using JNA. |
| `NowPlaying.java` | Reads Spotify's window title with JNA. Used by the HUD for the song name and the playing/paused state. |
| `MediaSession.java` | Runs the hidden PowerShell helper, parses its output, predicts a smooth position, saves the cover, and handles seeking. The main data source for the player screen. |

### Client code (`src/client/java/hippo/darktrack/client/`)

| File | Job |
|---|---|
| `DarktrackClient.java` | Client entrypoint. Registers the keys, the HUD element, and the pause-menu icon button (placed beside Mod Menu's button when present). Runs the per-tick logic. |
| `PlayerScreen.java` | The F9 player card: cover, title, artist, album, seekable track, and the Prev / Play-Pause / Next icons. |
| `SongHud.java` | The always-on HUD in the top-right corner. Shows the note icon, song name, track, times, and key indicators. |
| `CoverTexture.java` | Turns the cover PNG from the helper into a Minecraft texture that can be drawn. |
| `MusicScreen.java` | The old widget with plain buttons. No longer used. Can be deleted. |

### Resources (`src/main/resources/`)

| File | Job |
|---|---|
| `fabric.mod.json` | Mod metadata: ID, name, entrypoints, dependencies, icon, license. |
| `assets/darktrack/lang/en_us.json` | Display names for the key bindings and their category. |
| `assets/darktrack/textures/gui/sprites/music_icon.png` | The pause-menu button icon (a placeholder to be replaced). |
| `assets/darktrack/icon.png` | The mod's icon shown in Mod Menu. |

### Build files (project root)

| File | Job |
|---|---|
| `gradle.properties` | Minecraft, Fabric Loader, Loom, and Fabric API versions, plus the mod version. |
| `build.gradle`, `settings.gradle` | Gradle build setup from the Fabric template. |
| `.gitignore` | Keeps `build/`, `run/`, and `.gradle/` out of Git. |

## The helper at a glance

The mod starts **one** hidden Windows PowerShell process when the game launches. It loops every 300 ms and prints one line:

```
status<TAB>position ms<TAB>length ms<TAB>title<TAB>artist<TAB>album<TAB>cover version
```

`MediaSession` reads those lines on a background thread, so the game never waits on it. The helper is stopped when the game closes. For a seek, a second short PowerShell process runs once and exits.

Nothing leaves the computer: the helper only talks to Windows.

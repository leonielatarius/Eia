# Project Log – MP3 Player (Entwicklung interaktiver Anwendungen)

This file documents the project step by step. New explanations are added at the end as new entries.

## Contents

1. [Entry 1 – Übung 2: Player / Businesslogik (2026-10-28)](#entry-1--übung-2-player--businesslogik-2026-10-28)
2. [Entry 2 – The M3U playlist file default.m3u (2026-10-28)](#entry-2--the-m3u-playlist-file-defaultm3u-2026-10-28)
3. [Entry 3 – Übung 3 & 4: JavaFX user interface (2026-11-04)](#entry-3--übung-3--4-javafx-user-interface-2026-11-04)
4. [Entry 4 – Review against the exercise sheets, start problems fixed (2026-11-12)](#entry-4--review-against-the-exercise-sheets-start-problems-fixed-2026-11-12)
5. [Entry 5 – Übung 5: Layout & Skinning (2026-11-26)](#entry-5--übung-5-layout--skinning-2026-11-26)
6. [Entry 6 – Übung 6: Controller (2026-11-26)](#entry-6--übung-6-controller-2026-11-26)
7. [Entry 7 – Cover display and ID3 tags (2026-12-08)](#entry-7--cover-display-and-id3-tags-2026-12-08)
8. [Entry 8 – Übung 7: Concurrency (2026-12-08)](#entry-8--übung-7-concurrency-2026-12-08)
9. [Entry 9 – Übung 8: Beans & Binding (2026-12-08)](#entry-9--übung-8-beans--binding-2026-12-08)

---

## Entry 1 – Übung 2: Player / Businesslogik (2026-10-28)

### Background
- **Übung 1** built a simple console player: `play <file>`, `pause`, `volume`, `quit` (`MP3Player` + `KeyboardController`).
- **Übung 2** adds data objects (`Track`, `Playlist`) and a `PlaylistManager`. The player can now work with playlists: skip forward and back, shuffle, repeat.
- The library **mp3agic** (`Player/minim_library/mp3agic-0.9.1.jar`) reads the ID3 tags (title, artist, album) from the MP3 files.
- 34 songs are in `Player/music/`. `Player/.gitignore` keeps them out of GitHub.

### 1. Overall structure

The project uses **Variante 2** from the exercise sheet: a separate class loads the playlists, so the player only has to play them.

```
KeyboardController           ← reads what you type in the console
   │ calls                 │ calls
   ▼                       ▼
PlaylistManager          MP3Player              ← the actual player logic
   │ creates               │ plays the current     │ uses
   ▼                       ▼ playlist              ▼
Playlist ◄─────────────────┘                  SimpleAudioPlayer (minim library)
   │ consists of
   ▼
Track
```

Each class has one job:

| Class | Job | Analog version (from the slides) |
|---|---|---|
| `Track` | holds the information about one song | one cut-out song strip |
| `Playlist` | a name plus a list of tracks | the sheet of paper with the strips glued on |
| `PlaylistManager` | builds playlists from files | the person who cuts and glues |
| `MP3Player` | plays, skips, shuffles, repeats | the iPod |
| `KeyboardController` | turns typed text into method calls | your fingers on the buttons |

### 2. The data classes: `Track` and `Playlist`

[Track.java](Player/Track.java) is a simple data object, an **entity**. It stores:
- `title`, `artist`, `album`: read from the MP3's ID3 tags
- `length`: the length in seconds
- `fileName`: the path to the MP3 file, which the player needs to actually play it

It has only getters and a `toString()`, which builds the display text, e.g. `Frank Ocean - Moon River (3:08)`. The `%d:%02d` format turns 188 seconds into `3:08`: the minutes, then the seconds with two digits.

[Playlist.java](Player/Playlist.java) is a name plus an `ArrayList<Track>`. Its methods are `addTrack`, `getTrack(index)`, `size()` and `isEmpty()`. It doesn't do anything clever; it's a container.

### 3. `PlaylistManager`: loading playlists

[PlaylistManager.java](Player/PlaylistManager.java) has two ways to create a `Playlist`.

**a) `getPlaylist(m3uFileName)` reads an M3U file.**
An M3U file is a plain text file:
```
#EXTM3U
#EXTINF:221,Meret Becker - Grau
music/grau.mp3
```
- It reads every line with `Files.readAllLines`.
- Lines starting with `#` are skipped, because they are comments or extra info.
- Every other line is a path to an MP3. If the path is relative, it is resolved against the folder where the `.m3u` file is located (`baseDir`).
- `createTrack` turns each path into a `Track` object.

**b) `getAllTracks(rootDir)` scans a folder (the optional extension on the sheet).**
- `collectTracks` is **recursive**. It lists all files in the folder. A subfolder calls `collectTracks` again for that folder. A file ending in `.mp3` becomes a `Track`.
- `Arrays.sort(files)` keeps the order alphabetical.

**`createTrack(file)` reads the metadata with mp3agic:**
```java
Mp3File mp3 = new Mp3File(file.getPath());
length = mp3.getLengthInSeconds();
ID3v1 tag = mp3.hasId3v2Tag() ? mp3.getId3v2Tag() : mp3.getId3v1Tag();
```
- ID3 tags are information stored inside the MP3 file: title, artist, album and so on. There are two versions. ID3v2 is newer and preferred. Because `ID3v2` extends `ID3v1`, both fit into one `ID3v1` variable (polymorphism).
- **Fallback:** if a song has no tags, which is true for most of the YouTube downloads, the file name without `.mp3` is used as the title.
- If the file doesn't exist, it prints a warning and returns `null`, and that song is skipped.

### 4. `MP3Player`: the player logic

[MP3Player.java](Player/MP3Player.java) is the most important class. The exercise says the player must "manage its state internally", so here are its **fields**:

```java
private SimpleMinim minim;              // audio engine, created once
private SimpleAudioPlayer audioPlayer;  // the currently loaded song
private float currentVolume = 1f;       // remembered so a new song gets the same volume

private Playlist playlist;              // the current playlist
private List<Integer> order;            // playing ORDER (track indexes)
private int position;                   // where we are in "order"
private boolean shuffle, repeat;
private boolean trackLoaded;            // can "play" resume, or must it load a new song?
```

#### The key idea: `order` and `position`
The player doesn't walk through the playlist directly. It walks through a separate **order list** of indexes:

```
Playlist:  [A, B, C, D]     (indexes 0,1,2,3)
shuffle off → order = [0, 1, 2, 3]
shuffle on  → order = [2, 0, 3, 1]   (mixed)
position = 1  → current song = playlist.getTrack(order.get(1))
```
Because of this, shuffle never changes the playlist itself, only the order it is played in. `getCurrentTrack()` always means `playlist.getTrack(order.get(position))`.

#### The methods
- **`SimpleMinim(true)`** in the constructor: `true` turns on asynchronous playback. The music runs in the background, so the console can still accept commands. (Hint on page 11 of the sheet.)
- **`setPlaylist(p)`**: pauses, stores the new playlist, resets `position` to 0 and rebuilds `order`.
- **`play()`**, with no argument: if a song is loaded (`trackLoaded`), it **resumes** from where it paused. Otherwise it starts the current song from the playlist.
- **`play(int trackNumber)`**: the user counts from 1, Java from 0, hence `trackNumber - 1`. `order.indexOf(...)` finds where that song sits in the current order, which matters when shuffle is on.
- **`play(String fileName)`**: plays a single file outside the playlist. This is the method from Übung 1.
- **`skip()` / `skipBack()`**: move `position` forward or back. At the end (or start) of the list: with `repeat` on, it jumps to the other end; without it, it prints a message and stops.
- **`shuffle(on)`**: rebuilds `order`. When turned on, the **current song moves to the front** so the song that is playing doesn't jump. When turned off, `position` goes back to the song's normal index.
- **`volume(value)`**: the library has no working `setVolume`, so the value 0–1 is converted to **decibels** with `gain = 20 · log10(value)`. 1 → 0 dB (no change), 0.5 → about −6 dB, and 0 → −80 dB, which is effectively silent. `log10(0)` would be minus infinity, which is why 0 is handled separately.
- **Private helpers:**
  - `load()` pauses the old song, loads the new one and applies the stored volume.
  - `playCurrent()` loads and plays the current song.
  - `buildOrder()` fills `order` with 0..n-1 and mixes it with `Collections.shuffle` if shuffle is on.
  - `hasTracks()` checks that a playlist is loaded and not empty.

**Known limitation (also stated on the sheet):** when a song ends, the next one does **not** start automatically, because the library can't tell us yet when a song is finished.

### 5. `KeyboardController`: the console

[KeyboardController.java](Player/KeyboardController.java) is the **controller**. It contains no player logic; it only translates input into method calls.

**`start()` runs in this order:**
1. `loadDefaultPlaylist()` looks for `default.m3u` first, then for a `music` folder. It checks both the current folder (`.`) and `Player/`, because VS Code usually starts the program in the `Eia` folder.
2. `printHelp()` prints the list of commands.
3. A loop runs `while (running && scanner.hasNextLine())`:
   - It reads one line and skips it if empty.
   - `line.split("\\s+", 2)` splits it into **at most 2 parts**: the command and everything after it. The limit of 2 matters because file names can contain spaces.
   - A `switch` on the command decides what happens.
4. `quit` sets `running = false`. After the loop ends, it calls `mp3Player.stop()` and `System.exit(0)`.

**Details worth knowing:**
- `play` has three cases. No argument resumes; a number (`argument.matches("\\d+")`, meaning "digits only") plays that track number; anything else is treated as a file name.
- `parseOnOff`: `shuffle on` / `shuffle off` set the value directly, and `shuffle` with nothing after it **toggles** the current state.
- `volume` catches `NumberFormatException` for input like `volume abc` and `NullPointerException` for `volume` with no number.
- `printPlaylist()` marks the current song with `>`.
- The commands are `static final` constants. This avoids typos in the strings and keeps all commands in one place.

#### Console commands

| Input | What happens |
|---|---|
| `list` | show all songs with numbers |
| `play 12` | play song number 12 |
| `play` | start the current song or resume after pause |
| `play <file>` | play a single MP3 file |
| `pause` | pause |
| `next` / `prev` | next / previous song |
| `shuffle [on\|off]` | shuffle on/off (no argument toggles) |
| `repeat [on\|off]` | repeat the playlist on/off |
| `load <file.m3u>` | load an M3U playlist |
| `scan [folder]` | load all MP3s in a folder (default: `music`) |
| `volume 0.5` | volume (0 = silent, 1 = full) |
| `help` | show all commands |
| `quit` | exit |

### 6. A command from start to finish: `play 12`

```
You type "play 12"
 → KeyboardController: split → command="play", argument="12"
 → "12" is a number → mp3Player.play(12)
 → MP3Player: position = order.indexOf(11)
 → playCurrent(): getCurrentTrack() → Track "Frank Ocean - Moon River"
 → load(track.getFileName()) → minim.loadMP3File(...)  + volume
 → audioPlayer.play()  → music plays in the background
 → console is ready for the next command
```

### 7. Files and libraries

- `Player/minim_library/`: the jars for playback (SimpleMinim) and `mp3agic-0.9.1.jar` for the ID3 tags.
- `Player/music/`: the songs. Adding more songs: copy `.mp3` files into this folder and restart, or type `scan Player/music`.
- `Player/.gitignore`: keeps `music/` and `*.mp3` out of GitHub.
- `.vscode/settings.json` tells VS Code where to find the jars.

### Questions you might be asked, and short answers

- **Why Variante 2?** Each class has one job. The player stays small, and features like saving or deleting playlists can go into `PlaylistManager` later without changing the player.
- **Why the `order` list instead of shuffling the playlist?** The playlist stays unchanged, so shuffle can be switched off again and the original order comes back.
- **Why `SimpleMinim(true)`?** Without it, `play()` would block until the song ends, and the console would freeze.
- **Why gain in dB instead of volume?** `setVolume` isn't supported. Gain is logarithmic, which is why the formula uses `20·log10`.
- **What's missing?** Automatically playing the next song at the end of a track, and saving or deleting playlists, which are the greyed-out methods on the sheet.

---

## Entry 2 – The M3U playlist file default.m3u (2026-10-28)

### Why
The exercise sheet (page 8) says: *"Es soll mindestens eine Playlist automatisch geladen werden, die im Filesystem als M3U-Datei definiert ist."* Before this entry, the player only scanned the `music` folder. Now there is a real M3U file: [Player/default.m3u](Player/default.m3u).

### What the file looks like
```
#EXTM3U
#EXTINF:190,6LACK - Inwood Hill Park [Lyric Video]
music/6LACK - Inwood Hill Park [Lyric Video].mp3
#EXTINF:225,A$AP Rocky - Multiply (Official Audio) ft. Juicy J
music/A$AP Rocky - Multiply (Official Audio) ft. Juicy J.mp3
...
```
- `#EXTM3U`: the first line marks the file as an "extended M3U" playlist.
- `#EXTINF:<seconds>,<artist - title>`: extra info about the next song: its length in seconds and a display name.
- The line without `#` is the **path to the MP3**. It is relative to the folder of the `.m3u` file, so `music/...` means `Player/music/...`.
- The file is saved as UTF-8 so special characters (é, ’, ¥) are stored correctly.

It contains all 34 songs from `Player/music`, in alphabetical order. The lengths were read from the MP3s with mp3agic (`Mp3File.getLengthInSeconds()`).

### How it is used
- At startup, `loadDefaultPlaylist()` in `KeyboardController` looks for `default.m3u` **first** (in the current folder or in `Player/`). Only if there is none does it scan the `music` folder. The console shows `Playlist "default.m3u" geladen: 34 Tracks`.
- Loading goes through `PlaylistManager.getPlaylist("…/default.m3u")` (see Entry 1, section 3): lines starting with `#` are skipped, every other line becomes a `Track`. The title and artist shown in the player come from the ID3 tags, not from the `#EXTINF` line.
- The playlist's name is the file name (`default.m3u`).

### Making your own playlists
1. Create a new text file next to `default.m3u`, e.g. `Player/chill.m3u`.
2. Write `#EXTM3U` in the first line, then one `music/<filename>.mp3` per line. The `#EXTINF` lines are optional.
3. In the player: `load Player/chill.m3u` (or `load chill.m3u` if the program runs inside `Player/`).

The order of the lines is the playing order. To change the default playlist, edit `default.m3u`: reorder, delete or add lines.

### Git
`default.m3u` is a small text file and **is** committed (only `music/` and `*.mp3` are in `.gitignore`). On another PC the playlist is there, but the MP3s it points to are not. Copy the `Player/music` folder over, and the player loads the same playlist there.

### Possible questions
- **What is M3U?** A plain text format for playlists: one file path per line, plus optional `#` info lines.
- **Why relative paths?** So the playlist still works if the project folder is somewhere else, e.g. on another PC.
- **What happens if a song in the M3U is missing?** `createTrack` prints `Datei nicht gefunden, wird uebersprungen: …` and that song is left out. The rest of the playlist still loads.

---

## Entry 3 – Übung 3 & 4: JavaFX user interface (2026-11-04)

### What changed
- The console control (`KeyboardController`) is replaced by a **JavaFX application** with two main views: **Player** and **Playlist**.
- New project folder **`MP3PlayerFX/`**, based on the course template `MP3PlayerFxTemplate` from read.mi (Gradle project). The console version in `Player/` stays as it is (Übung 1 & 2).
- The business classes from Übung 2 were moved into the package `de.hsrm.mi.enia.mp3player.business` and extended for the GUI.

### Starting the app
- **VS Code:** Gradle icon in the sidebar → `MP3PlayerFX` → Tasks → application → **run**.
- **Terminal:** in the folder `MP3PlayerFX`: `.\gradlew run`
- Tests: `.\gradlew test`

At startup the app loads `default.m3u`. It looks in `MP3PlayerFX/` first, then in `../Player/` (the playlist from Entry 2 with the songs in `Player/music`). With **"Playlist oeffnen …"** in the Playlist view you can load any other `.m3u` file.

### Project structure
```
MP3PlayerFX/
├── build.gradle              Gradle build: JavaFX plugin, libs/ folder as dependencies
├── libs/                     course jars: SimpleMinim, mp3agic, eia_ui (ImageViewPane)
└── src/
    ├── main/java/de/hsrm/mi/enia/mp3player/
    │   ├── StarterApp.java          main(): starts the JavaFX application
    │   ├── business/                logic, knows nothing about JavaFX
    │   │   └── Track, Playlist, PlaylistManager, MP3Player
    │   └── presentation/            everything you see
    │       ├── MP3PlayerGUI         the Application: creates everything, switches views
    │       ├── PlayerView           main view 1
    │       ├── PlaylistView         main view 2
    │       ├── NavigationBar        tabs "Player" / "Playlist"
    │       ├── CoverPane            cover + title + artist
    │       ├── ProgressPane         0:42 ───●──── 3:10
    │       ├── ControlPane          ⇄  ⏮ ▶ ⏹ ⏭  ↻ 🔈──
    │       ├── VolumePane           volume slider
    │       └── SnackBar             error messages as an overlay layer
    └── test/java/.../MP3PlayerTest.java   unit tests for the business classes
```
**`business` and `presentation` are separate packages.** The business classes don't import anything from JavaFX. The GUI uses the business classes, never the other way round.

**Change to the template's `build.gradle`:** the template requires a Java 21 *toolchain*. Only JDK 24 is installed here, so Gradle couldn't find Java 21. It now uses the installed JDK and compiles for Java 21 (`sourceCompatibility = 21`). JavaFX 21 runs on Java 17 and newer.

### Sitemap (main views and layers)
```
┌──────────────── Window (Scene) ─────────────────┐
│  StackPane (root)                               │
│   ├─ layer 1: BorderPane                        │
│   │     top:    NavigationBar [Player|Playlist] │
│   │     center: PlayerView  OR  PlaylistView    │
│   └─ layer 2: SnackBar (error messages)         │
└─────────────────────────────────────────────────┘
```
- **Player:** the "listening" scenario: what's playing now and how to control it.
- **Playlist:** the "choosing" scenario: all songs, pick one, load a different playlist. The control bar is here too, so you can pause/skip without switching views.
- Error messages appear as a **layer** on top (StackPane) instead of a popup window, as the sheet asks ("keine Popup-Fenster aus den 80ern"). This is the Material Design "Snackbar": a dark bar at the bottom that disappears after 4 seconds.

### The views and components

**Rule from the sheet:** elements that belong together are combined into one component class that **extends a Pane class**. The main views are put together from these components.

| Class | extends | Contains | Elastic behaviour |
|---|---|---|---|
| `PlayerView` | `BorderPane` | center: `CoverPane`, bottom: `ProgressPane` + `ControlPane` | the center gets all extra space |
| `PlaylistView` | `BorderPane` | top: name + "Playlist oeffnen", center: `ListView`, bottom: `ControlPane` | the list grows, long titles get "…" |
| `CoverPane` | `BorderPane` | `ImageViewPane` with cover (or ♪ placeholder), title, artist | cover scales with the window |
| `ProgressPane` | `HBox` | position label, `Slider`, length label | slider stretches (`Hgrow ALWAYS`) |
| `ControlPane` | `HBox` | shuffle, ⏮ ▶/⏸ ⏹ ⏭, repeat, `VolumePane` | spacers grow, buttons stay centred |
| `VolumePane` | `HBox` | icon + slider (0–100) | slider shrinks down to 40 px when narrow |
| `NavigationBar` | `HBox` | two `ToggleButton`s in a `ToggleGroup` | both tabs share the width |
| `SnackBar` | `Label` | message text | max. 360 px wide, wraps lines |

**Reusability:** `ControlPane` is used **twice**, once in the PlayerView and once in the PlaylistView. In JavaFX a node can only have one parent, so there are two instances. Both show the same player state because both read it from the same `MP3Player`.

**`ImageViewPane`** (from `eia_ui.jar`, page 9 of the sheet): a normal `ImageView` doesn't grow with its parent. Wrapped in an `ImageViewPane`, it scales with the window. `setPreserveRatio(true)` keeps the cover from being stretched.

**Cover image:** `PlaylistManager.createTrack` reads it from the ID3v2 tag with `getAlbumImage()` and stores the bytes in `Track.cover`. `CoverPane` turns them into an `Image`. The YouTube downloads have no cover, so the ♪ placeholder is shown.

### Tested window sizes (elastic layout)
Tested at 420×640 (start size), 900×600 (wide) and 360×560 (narrow):
- **Wide:** the cover area gets bigger, the progress slider stretches, the play buttons stay centred, shuffle stays left, repeat and volume stay right.
- **Narrow:** the volume slider gets shorter, long titles end with "…", nothing is cut off and there is no horizontal scrollbar.
- Minimum window size: 340×480 (`setMinWidth/Height`), so the controls always fit.

### How the GUI and the player work together

**1. Start (`MP3PlayerGUI`)**
- `init()` creates the business objects (`PlaylistManager`, `MP3Player`) and loads `default.m3u`. This runs *before* the window exists, so error messages are collected in `startupMessages` and shown later.
- `start(stage)` builds the views, the layers and the scene (420×640) and shows the window.
- `stop()` is called when the window is closed: it stops the timeline and the music (`player.close()`).

**2. Button click → player**
Every component gets the `MP3Player` in its constructor and calls it directly:
```java
skipButton.setOnAction(e -> player.skip());
```
The play button decides: `player.isPlaying()` ? `pause()` : `play()`.

**3. Player → display: the update timeline**
The player doesn't tell the GUI when something changes (no events yet). Instead a `Timeline` runs every 200 ms:
```java
player.update();        // detect end of song → next song
playerView.update();    // cover/title, position, play/pause icon
playlistView.update();  // highlight current song
```
Every `update()` reads the state from the player and adjusts the display. Because of this, the two `ControlPane`s and `VolumePane`s stay in sync.

**4. Errors → SnackBar**
`MP3Player` and `PlaylistManager` have `setErrorHandler(Consumer<String>)`. The GUI passes `snackBar::show`, so messages like "Ende der Playlist erreicht" appear in the window. The business classes still don't know JavaFX; they only call a function. (Default: `System.out::println`, so the tests and the console still work.)

### Changes to the business classes (compared to Übung 2)
| New / changed | Why |
|---|---|
| `Track.cover`, `getCover()` | cover image for the CoverPane |
| `Track.formatTime(seconds)` | "3:08" format, used by several views |
| `MP3Player.stop()` | the sheet asks for Play/Pause/**Stop**: pause + back to 0:00 |
| `getPosition()`, `getLength()` (ms), `seek(ms)` | progress display and seeking with the slider (`SimpleAudioPlayer.position()/length()/cue()`) |
| `playTrack(index)` | click on a song in the list (index starts at 0) |
| `isPlaying()`, `getCurrentIndex()`, `getVolume()` | the GUI reads the state for the display |
| `update()` | **automatically plays the next song**: if `playing` is true but the audio player has stopped near the end of the song (< 1 s left), the song is over → `skip()`. At the end of the playlist without repeat: `stop()`. |
| `skipBack()` | like real players: after more than 3 s it first jumps back to the start of the song |
| `close()` | the old `stop()` (ends Minim), renamed because `stop()` now means "stop button" |
| `setErrorHandler(...)` | messages go to the GUI instead of `System.out` |
| `PlaylistManager.getDefaultPlaylist(dirs...)` | searches `default.m3u` in several folders |

**Why the `playing` flag?** `audioPlayer.isPlaying()` is `false` in two cases: the user paused, *or* the song ended. `playing` stores what the user wants. Only "user wants to play, but nothing is playing, and we're at the end" means the song is over. This was tested: at the end, `isPlaying()` becomes `false` and `position()` is about 80 ms before `length()`.

### Unit tests (`MP3PlayerTest`)
The template's placeholder test always failed on purpose ("bitte loeschen"). It was replaced by 5 real tests for the classes that work without audio output: `formatTime`, `Playlist`, loading an M3U (comments/blank lines skipped, missing files reported), missing `default.m3u`. Run them with `.\gradlew test`.

### Not done yet / next steps
- **Wireframes & sitemap as drawings:** the sheet asks you to design the views with wireframes first (sitemap + detail views at two sizes). The structure above and the tested window sizes can serve as a basis, but drawing the wireframes is your own design task.
- **Skinning / CSS:** the sheet says fine-tuning and skinning come next time. Right now it uses JavaFX's default look (Modena); the icons are Unicode characters (⏮ ▶ ⏸ ⏹ ⏭ ⇄ ↻).
- **Settings view** (optional third main view).
- **Events instead of polling:** the timeline asks the player every 200 ms. A later step could have the player send events (e.g. JavaFX properties / observer), so the GUI only updates when something really changes.

### Possible questions
- **Why `extends BorderPane` / `HBox`?** Each component *is* a layout container that arranges its own children. The main view just inserts it like any other node: modular and reusable.
- **Why is the root a `StackPane` and not the PlayerView?** To have **layers**: the current view at the bottom, the error message on top. The sheet suggests a StackPane for this. The main views are swapped inside it (`mainPane.setCenter(...)`).
- **Why `SimpleMinim(true)`?** Asynchronous playback. Otherwise `play()` would block the JavaFX thread and the window would freeze.
- **Why the Timeline and not a `Thread`?** A Timeline runs on the JavaFX thread, so it can change labels and sliders directly. A separate thread would have to use `Platform.runLater`.
- **Why does the progress slider only seek on release?** While dragging, the timeline would otherwise reset the slider to the playing position, and every intermediate value would jump in the song. `update()` skips the slider while it is pressed.

---

## Entry 4 – Review against the exercise sheets, start problems fixed (2026-11-12)

The whole project was checked against the three exercise sheets (Übung 1, 2, 3 & 4) and tested: build, unit tests, the console player, and the GUI (start, switching views, clicking a song, error message, wide/narrow window, closing the window).

### Why the GUI did not start
1. **OneDrive locked the `build` folder.** The project is inside OneDrive. OneDrive turns the folders in `MP3PlayerFX/build` into read-only placeholders, so Gradle failed with `Unable to delete directory ...\build\...` and nothing was built or started. This happened again on every rebuild.
   **Fix:** `build.gradle` now puts the build folder outside OneDrive when the project is in OneDrive: `~/.gradle/project-builds/MP3PlayerFX`. Elsewhere (e.g. on another PC) nothing changes.
2. **Started from VS Code, no playlist was loaded.** VS Code starts the program in the workspace folder `Eia`, Gradle starts it in `MP3PlayerFX`. `default.m3u` was only searched in `.` and `../Player`, so with VS Code the player started empty ("Kein Song ausgewaehlt").
   **Fix:** the search list is now `{ ".", "../Player", "Player" }`. In addition, `.vscode/launch.json` has two start configurations: **"MP3PlayerFX (JavaFX-GUI, Uebung 3 & 4)"** (runs in `MP3PlayerFX/`) and **"Konsolen-Player (Uebung 1 & 2)"**.

### How to start now
- **VS Code:** Run and Debug (Ctrl+Shift+D) → choose "MP3PlayerFX (JavaFX-GUI, Uebung 3 & 4)" → ▶. Or Gradle icon → MP3PlayerFX → Tasks → application → run.
- **Terminal:** in `MP3PlayerFX`: `.\gradlew run` (tests: `.\gradlew test`).

### What did not match the sheets, and was changed
| Before | Sheet says | Now |
|---|---|---|
| Scene root was an extra `StackPane` wrapping a `BorderPane`; the views were swapped inside it | "Natürlich soll eine dieser Views dann als Root in der Szene angelegt werden" | `PlayerView` / `PlaylistView` are the root themselves. Switching: `scene.setRoot(playerView)` / `scene.setRoot(playlistView)` in `MP3PlayerGUI` |
| Error layer only in the wrapper | "Zusatzinformationen als Ebenen … über einen StackPane stapeln" | Each main view **extends `StackPane`**: layer 1 is the content (`BorderPane`), layer 2 is its own `SnackBar`. `MP3PlayerGUI.showMessage` shows the message in the view that is currently visible |
| One shared `NavigationBar` | – | Each view has its own `NavigationBar(playerActive, …)`; the tab of its own view is always marked |
| A click **anywhere** in the list (also on the scrollbar or empty space) restarted the selected song | "Auswahl eines Songs aus der Playlist" | Only a click on a song row (`TrackCell`) or Enter plays it |
| If a song file was missing, the old song kept playing while the new title was shown | "Anzeige von Fehlermeldungen" | `playCurrent()` stops the old song, then shows the error |
| `Player/__MACOSX/`, `.DS_Store` in the repository | – | removed, added to `Player/.gitignore` |

### Checked and correct (no change needed)
- **Übung 1:** `MP3Player` with `play(fileName)`, `play()`, `pause()`, `volume(0..1)` via `setGain` in dB; `SimpleMinim(true)` for asynchronous playback; `KeyboardController` with constants for the commands (`play Dateiname`, `pause`, `play`, `volume 0.2`, `quit`).
- **Übung 2:** Variante 2 (`PlaylistManager` loads, `MP3Player` plays); `Track`, `Playlist` with a name; M3U loading with mp3agic; `setPlaylist`, `skip`, `skipBack`, `shuffle`, `repeat`. The console version in `Player/` compiles and loads all 34 tracks from `default.m3u`.
- **Übung 3 & 4:** all player functions from the sheet (Play/Pause/Stop, Skip/Skip back, Shuffle + Repeat, Volume, title + cover, position/length, playlist, choosing a song, current song highlighted, error messages); components are classes that extend Pane classes (`CoverPane`, `ProgressPane`, `ControlPane`, `VolumePane`, `NavigationBar`); `ImageViewPane` from `eia_ui.jar` for the cover; elastic layout; `ControlPane` reused in both views; no popup windows for messages.

### New structure of the window
```
Scene
 └─ root = PlayerView  (or PlaylistView, switched with scene.setRoot)
      StackPane
       ├─ layer 1: BorderPane
       │     top:    NavigationBar [Player|Playlist]
       │     center: CoverPane            (PlaylistView: ListView)
       │     bottom: ProgressPane + ControlPane
       └─ layer 2: SnackBar (error messages)
```

### Still your own task
- **Wireframes and sitemap as drawings** (sheet 3 & 4, page 4): two window sizes per view. The structure above can be your sitemap.
- **Skinning / Material Design look:** comes in the next exercise (CSS).
- "Playlist oeffnen …" uses the system file dialog (`FileChooser`). It is not required by the sheet; it is an extra.

### Possible questions
- **Why is each main view a `StackPane`?** So the view can be the scene root *and* still have layers: the content at the bottom, the error message on top.
- **Why does each view have its own `SnackBar` and `NavigationBar`?** A JavaFX node can only have one parent. Two instances of the same reusable component is the normal way.
- **Why is the build folder outside OneDrive?** OneDrive locks files while syncing them, and Gradle has to delete and rewrite the build folder on every build.

---

## Entry 5 – Übung 5: Layout & Skinning (2026-11-26)

### What the sheet asks
1. **Layout first, in Java:** spacing, alignment and how elements grow are set with the JavaFX API (`setSpacing`, `setAlignment`, `setPadding`, `HBox.setHgrow`, …). CSS can still override them.
2. **Appearance in `application.css`:** colours, shapes, fonts, icons. CSS rules are linked through class names, **style classes** set in code, and **ids**.
3. **Icons in an asset folder**, one subfolder per button, with an icon for every state (pseudo-class) of the button. Icons from Material Design.

### Project structure (new parts)
```
MP3PlayerFX/src/main/resources/
├── application.css                  all styling
└── assets/icons/
    ├── shuffle/    normal.png  hover.png  pressed.png  disabled.png  selected.png
    ├── repeat/     normal.png  hover.png  pressed.png  disabled.png  selected.png
    ├── skip-back/  normal.png  hover.png  pressed.png  disabled.png
    ├── stop/       normal.png  hover.png  pressed.png  disabled.png
    ├── skip/       normal.png  hover.png  pressed.png  disabled.png
    ├── play/       normal.png          (white, sits on the round blue button)
    ├── pause/      normal.png
    ├── volume/     normal.png
    ├── open-playlist/      normal.png
    └── cover-placeholder/  normal.png  (shown when a song has no cover)
```
The icons are the official **Material Icons** shapes (Apache 2.0 licence), rendered once as PNG files in each state's colour (grey = normal, indigo = hover/selected, dark indigo = pressed, light grey = disabled).

`MP3PlayerGUI` loads the stylesheet:
```java
scene.getStylesheets().add(getClass().getResource("/application.css").toExternalForm());
```
Paths in the CSS (`url("assets/icons/play/normal.png")`) are relative to the CSS file.

### How `application.css` is organised
1. **Colours and font** in `.root`: own colour variables (*looked-up colours*) such as `-primary: #3F51B5` (Indigo), `-text-secondary`, … Every other rule uses these names, so changing the colour scheme means changing one line.
2. **Standard elements** (sheet: "alle Standard-GUI-Elemente … neues Skinning"): `.slider` (thin track, round thumb), `.list-view` / `.list-cell` (card with shadow, no zebra stripes), `.scroll-bar` (thin, no arrows), `.tooltip`.
3. **Style classes** set in code with `getStyleClass().add(...)`:

| Style class | Used for | Look |
|---|---|---|
| `icon-button` | all player buttons | transparent background, round highlight on hover/pressed (the example from the lecture) |
| `nav-tab`, `nav-bar` | Player/Playlist tabs | flat, active tab blue with underline |
| `text-button` | "Playlist oeffnen" | Material text button: no frame, blue bold text |
| `song-title`, `song-artist`, `headline`, `time-label`, `track-*` | texts | size, weight, colour |
| `cover-card` | cover area | white card with rounded corners and shadow |
| `snackbar` | error messages | dark bar (moved out of the Java code) |

4. **Ids** for single elements, mainly the icons. Every button has an id (`setId("shuffle-button")`), and the CSS has one rule per **pseudo-class**:
```css
#shuffle-button          { -fx-graphic: url("assets/icons/shuffle/normal.png"); }
#shuffle-button:hover    { -fx-graphic: url("assets/icons/shuffle/hover.png"); }
#shuffle-button:selected { -fx-graphic: url("assets/icons/shuffle/selected.png"); }
#shuffle-button:pressed  { -fx-graphic: url("assets/icons/shuffle/pressed.png"); }
#shuffle-button:disabled { -fx-graphic: url("assets/icons/shuffle/disabled.png"); }
```
The order matters: with the same specificity, the later rule wins. So "pressed" beats "selected", and "selected" beats "hover".

### Own pseudo-classes
JavaFX lets you define your own pseudo-classes, which the CSS can then use like `:hover`:
- **`:playing`** on the play button (`ControlPane`): `playButton.pseudoClassStateChanged(PLAYING, player.isPlaying())`. The CSS rule `#play-button:playing` swaps in the pause icon. Before, the Java code changed the button **text** to ▶/⏸; now Java only says *which state* the button is in, and the CSS decides *what it looks like*.
- **`:current`** on the playlist row of the song that is playing (`PlaylistView.TrackCell`): CSS gives it a blue bar on the left and a bold blue title. Before, the Java code set the font and added a "▶" to the text.

### What was moved out of the Java code
All `setFont(...)` and `setStyle(...)` calls are gone (checked: none are left in `src/main/java`). The Unicode symbols (⇄ ⏮ ▶ ⏹ ⏭ ↻ 🔈 ♪) were replaced by the icon PNGs.

### Layout changes (in Java, as the sheet asks)
- The navigation bar now spans the whole window width (negative margin against the view padding), with 16 px space below it.
- Long song titles end with "…" instead of pushing the window wider (`setMinWidth(0)`).
- Time labels have a fixed minimum width, so the progress slider doesn't jump when the time gets longer.
- Buttons can't be squeezed smaller than their icon (`setMinSize(USE_PREF_SIZE, …)`).
- Minimum window width is now **380 px**. With the bigger icons, the control bar needs this much room.

Tested at 420×640 (start size), 380×480 (minimum) and 900×560 (wide): everything fits, the cover card grows, the play buttons stay centred. Also tested: hover (icon turns blue), shuffle on (`:selected`), playing song (`:playing` → pause icon, `:current` row highlighted). The highlighted row also fixes the old contrast problem: the grey artist text on the blue selection bar was hard to read.

### Possible questions
- **Why PNGs per state and not one icon recoloured?** The sheet asks for an icon per pseudo-class in the asset folder. JavaFX can't recolour an image by CSS, so each state has its own image.
- **Why ids for icons, but style classes for the rest?** A style class describes a *group* (all icon buttons look alike). An id is *one specific* element (only the shuffle button has the shuffle icon).
- **Why is the layout in Java and not in CSS?** The sheet says so: layout is part of the component's structure. CSS could still override it (e.g. `-fx-padding`), but colours and icons belong only in CSS.
- **What is a looked-up colour?** A variable defined in `.root` (e.g. `-primary`) that other rules use by name. Like a constant in Java.

---

## Entry 6 – Übung 6: Controller (2026-11-26)

### What the sheet asks
1. **Try the three usual controller forms** in a small app with two buttons: a stateless controller as a **lambda**, a stateful controller as an **anonymous class** (counts clicks), and a stateful, resettable controller as a **member class** reachable through a variable, with a second button that resets it.
2. **Connect the business logic:** the app creates the business objects and hands them to the controllers. Resources are freed when the app closes.
3. **Player listeners:** Skip, Skip back and Stop are stateless. **Play/Pause is stateful**: it switches between play and pause function and symbol. Stop must reset the play button.

### Part 1: the controller demo
New package `de.hsrm.mi.enia.controllerdemo` (kept apart from the player):
- [ControllerDemo.java](MP3PlayerFX/src/main/java/de/hsrm/mi/enia/controllerdemo/ControllerDemo.java): the app with "0 Klicks" and "Reset".
- [ControllerDemoStarter.java](MP3PlayerFX/src/main/java/de/hsrm/mi/enia/controllerdemo/ControllerDemoStarter.java): `main()`, like `StarterApp` (a class that doesn't extend `Application`, so JavaFX starts from the classpath).

**Start it:** VS Code → Run and Debug → "Controller-Demo (Uebung 6, Teil 1)", or in `MP3PlayerFX`: `.\gradlew runControllerDemo`. The output appears in the console.

All three controllers listen to the same count button. `addEventHandler` lets one button have several listeners; `setOnAction` would allow only one.

| Form | Code | State | Can be reset? |
|---|---|---|---|
| Lambda | `e -> System.out.println("Lambda-Controller aufgerufen")` | none | nothing to reset |
| Anonymous class | `new EventHandler<ActionEvent>() { private int clicks; … }` | `clicks` | **no**: there is no variable and no class name to reach it |
| Member class | `private class ClickCounter implements EventHandler<ActionEvent>`, stored in the field `clickCounter` | `clicks` | **yes**: `resetButton.setOnAction(e -> clickCounter.reset())` |

Tested: 3 clicks, Reset, 1 click → console:
```
Anonyme Klasse: 4 Klicks (wird nie zurueckgesetzt)
Member-Klasse: 1 Klicks
```
and the button says "1 Klick". This shows the difference: only the member class can be reached from outside.

The member class can also use the outer class's fields (`countButton.setText(...)`), because a non-static inner class always belongs to an object of the outer class.

### Part 2: listeners in the player (`ControlPane`)
The sheet says the listeners of complex UI components are defined **directly in the view**. So they are in [ControlPane.java](MP3PlayerFX/src/main/java/de/hsrm/mi/enia/mp3player/presentation/ControlPane.java):

| Button | Listener form | Why |
|---|---|---|
| Skip, Skip back | lambda `e -> player.skip()` | stateless, one business method |
| Shuffle, Repeat | lambda | stateless; the toggle button itself holds on/off |
| Stop | lambda `e -> { player.stop(); playPauseController.reset(); }` | stateless, but resets the play button (sheet: "muss sich der Play-Button … zurücksetzen") |
| Play/Pause | member class `PlayPauseController` | **stateful**: field `playing` decides what a click does and which symbol is shown |

```java
private class PlayPauseController implements EventHandler<ActionEvent> {
    private boolean playing = false;   // false: shows Play, true: shows Pause

    public void handle(ActionEvent event) {
        if (playing) player.pause(); else player.play();
        setPlaying(player.isPlaying());   // play() can fail, e.g. empty playlist
    }
    public void reset() { setPlaying(false); }          // called by Stop
    public void setPlaying(boolean playing) { … }       // symbol via :playing, tooltip "Play"/"Pause"
}
```
- **Why a member class and not an anonymous class?** The Stop listener has to reset it, so it must be reachable through a variable (`playPauseController`), exactly like the click counter in part 1.
- **Why not just `playing = !playing`?** If the playlist is empty, `play()` does nothing. The button asks the player whether it really plays.
- The symbol is changed through the pseudo-class `:playing` from Übung 5, so the Java code still doesn't contain any icons.

**Note from the sheet:** right now Stop has to reset the play button "from outside". The state can also change without a click (song ends, last song of the playlist, click in the other view's ControlPane). That's why `ControlPane.update()`, called by the timeline every 200 ms, calls `playPauseController.setPlaying(player.isPlaying())`. The sheet announces that a later exercise will **observe** the state (properties/listeners), so this polling can then go away.

Tested: Play → pause symbol, song runs (0:03); Stop → play symbol, position 0:00.

### Business logic and freeing resources (already in place)
- `MP3PlayerGUI.init()` creates `PlaylistManager` and `MP3Player`, and hands the player to the views and from there into the controllers (constructor `ControlPane(MP3Player player)`).
- `MP3PlayerGUI.stop()` is called when the window is closed: it stops the update timeline and calls `player.close()`, which pauses the music and ends Minim (`minim.stop()`). Tested: closing the window while a song is playing ends the process.
- The console control (`KeyboardController`) isn't used in the JavaFX project; only the archived console version in `Player/` (Übung 1 & 2) still has it.

### Possible questions
- **When lambda, when anonymous class, when member class?** Lambda: no state, short. Anonymous class: own state, but used in only one place and never needed from outside. Member class: own state *and* other code needs to reach it (reset), or it is used more than once.
- **Why can a lambda not count clicks?** A lambda has no fields. It can only use effectively final local variables, which it can't change.
- **What is the event source, what is the listener?** The button is the source; it creates an `ActionEvent` and calls `handle()` on every registered listener.
- **`setOnAction` vs. `addEventHandler`?** `setOnAction` sets exactly one handler (replacing the old one). `addEventHandler` adds one more.

---

## Entry 7 – Cover display and ID3 tags (2026-12-08)

### Why
The cover was never shown and every song said "Unbekannter Interpret". This is not a bug in the program: the MP3 files in `Player/music` are downloads without ID3 tags and without an embedded cover. Übung 3 & 4 asks for the current song "inkl. Coverbild", so the cover handling was made more robust, and real covers can now be shown.

### Where the cover comes from
- The cover is stored **inside the MP3 file**, in the ID3v2 frame **APIC** (VL 02). ID3v1 cannot hold an image.
- `PlaylistManager.createTrack` reads it with mp3agic: `id3v2Tag.getAlbumImage()` returns the image bytes, which are stored in `Track.cover`.
- `CoverPane` turns the bytes into a JavaFX `Image`. If there is no cover, or JavaFX can't read the format (e.g. WebP), the placeholder icon is shown.

### What changed
| File | Change | Why |
|---|---|---|
| `PlaylistManager` | Title, artist and album come from ID3v2 first; an empty field falls back to ID3v1 (`firstNonEmpty(...)`) | Before, as soon as a file had an ID3v2 tag, values that only existed in ID3v1 were lost |
| `PlaylistManager` | If the MP3 has no cover, `cover.jpg`, `cover.png`, `folder.jpg` or `folder.png` in the song's folder is used (`readFolderCover(...)`) | Fallback cover per folder/album, like the attribute `coverFile` of the playlist in VL 02 |
| `CoverPane` | `new Image(stream, 600, 600, true, true)` | Embedded covers are often 3000 px; loading them scaled down saves memory (about 36 MB per 3000×3000 image). The ratio is kept and the image is scaled smoothly |
| `MP3PlayerTest` | New tests `ohneCoverIstCoverNull` and `coverJpgImOrdnerWirdAlsErsatzCoverGenommen` | Cover loading is tested without a real audio file |

Checked: all 7 unit tests pass. With a real MP3 that has the title + cover in ID3v2 and only the artist + album in ID3v1, all four values are read correctly.

### How to add covers to the MP3s (Mp3tag)
1. Tools → Options → Tags → Mpeg: write **ID3v2.3 UTF-16** only (mp3agic reads it most reliably).
2. Open the `music` folder.
3. Select all → Convert → **Filename - Tag** with `%artist% - %title%` (our file names already have this form).
4. Right-click the cover field → Add cover. Square JPG or PNG, 500–1000 px, under 500 KB. **No WebP**.
5. Save (Ctrl+S).

Quick test without Mp3tag: put any square `cover.jpg` into `Player/music/`; all songs without an own cover then show it.

### Still to do
- Check in 2–3 royalty-free, tagged MP3s with covers (e.g. in `MP3PlayerFX/music/`), because `Player/music` is not in Git.
- Übung 8: the song change will come from the playback thread, so `CoverPane.update(...)` must then be called via `Platform.runLater(...)`.

### Possible questions
- **Why can't ID3v1 have a cover?** ID3v1 is a fixed 128-byte block at the end of the file with only text fields. Images only exist in ID3v2 (frame APIC).
- **Why is the image scaled down when loading and not only by the `ImageView`?** The `ImageView` only scales the display; the full image would still be in memory. The `Image` constructor with a size decodes it smaller right away.
- **Why is the cover stored as `byte[]` in `Track` and not as `Image`?** `Track` is a business class and must not know JavaFX. The presentation layer turns the bytes into an `Image`.

---

## Entry 8 – Übung 7: Concurrency (2026-12-08)

### What the sheet asks
1. **Playback in its own thread:** use Minim *blocking* again (`new SimpleMinim()` without `true`) and move the `play()` call of the `SimpleAudioPlayer` into a thread that the **player itself** starts.
2. **Automatic playback:** when a song ends, the thread starts the next one. Only if the song really ended, not if it was stopped, paused or skipped. Shuffle and repeat decide what happens at the end of the playlist.
3. **Load the playlist concurrently** with a class from `javafx.concurrent`, not in `init()` (there is no Application Thread yet).

### How the playback thread works (`MP3Player`)
- `SimpleAudioPlayer.play()` in blocking mode starts the song and then waits (checks `isPlaying()` every 250 ms) until the song **ends** or someone calls **`pause()`**.
- `startPlaybackThread()` starts a new daemon thread `MP3Player-Wiedergabe-<n>` that calls `play()`. When `play()` returns, the thread calls `playbackEnded(id)`.
- **Ended or interrupted?** Every playback thread gets a number (`playbackId`). Pause, Stop, Skip, a new song or a new playlist all go through `haltPlayback()`, which **increases the number** and pauses the audio player. When a thread ends and its number is no longer the current one, it was interrupted → nothing happens. If the number still matches, the song ended naturally → `moveToNext()`:
  - next song in the order, or
  - at the end of the playlist: with **repeat** back to the start (with **shuffle** a new random order for the new round), without repeat **stop** (time back to 0:00, play button shows "Play").
- **Thread safety:** the public methods are `synchronized`, because they are called from two threads: the JavaFX thread (buttons, display) and the playback thread (song end). No method waits for a thread (`join`), so there can be no deadlock.
- The old 200 ms polling `player.update()` and the guess "stopped less than 1 s before the end = song over" are gone.

Also fixed in this step:
- **Broken MP3:** if Minim can't open a file, `load()` shows "Datei kann nicht abgespielt werden" instead of crashing with a `NullPointerException`.
- **Shuffle on an empty playlist** no longer creates an invalid order `[0]`.
- New method `hasPlaylist()` (as in VL 06).

### Loading the playlist step by step (`PlaylistLoader`, new)
- `PlaylistLoader.loadM3u(file)` gives the player an **empty playlist** with the file's name right away and starts a `javafx.concurrent.Task<List<Track>>` in a daemon thread `Playlist-Laden`.
- `call()` (background thread) first reads only the entries of the M3U (`PlaylistManager.readPlaylistEntries`, fast), then loads one track after the other (`PlaylistManager.loadTrack`, mp3agic).
- **Extension from the sheet ("Playlist füllt sich Schritt für Schritt"):** every 5 songs the task calls `updateValue(List.copyOf(loaded))`. A listener on `task.valueProperty()` runs on the Application Thread and appends the new tracks with `player.addTrack(target, track)`. The first songs appear and can be played while the rest is still loading. A copy is passed so the GUI never sees a list that is still being changed.
- `updateMessage("Lade 12/34 ...")` + `updateProgress(...)`: the `PlaylistView` shows the progress next to the playlist name (`statusLabel` bound to `statusProperty()`).
- `MP3Player.addTrack(target, track)`: ignores the track if another playlist was set in the meantime. With shuffle the new track goes to a random position after the current song.
- Opening another playlist while one is loading **cancels** the old task (`cancel()`, checked with `isCancelled()` in the loop).
- Missing files are reported at the end ("3 Song(s) aus default.m3u nicht gefunden").
- `MP3PlayerGUI.init()` only creates the business objects. `start()` shows the window first, then finds `default.m3u` (`findDefaultPlaylist`) and loads it with the `PlaylistLoader`. "Playlist oeffnen" uses the same loader. This matches the sheet: the FX concurrent classes need the Application Thread, so the loading moved from `init()` into the controller part of the GUI.

### Messages from other threads
Error messages can now come from the playback thread (e.g. a missing file at auto-advance) or from the loading thread. A view may only be changed on the Application Thread, so `MP3PlayerGUI` passes this handler to both business classes:
```java
Consumer<String> threadSafeMessage = message -> Platform.runLater(() -> showMessage(message));
```
The business classes still don't know JavaFX.

### What the timeline still does
The 200 ms `Timeline` now only **displays** the state (position, current song, play icon). Übung 8 replaces it with properties and listeners.

### Tested
The whole project (including all JavaFX classes) compiles with the JavaFX 21 and JUnit 5.12 jars from the Gradle cache; all **9 unit tests** pass (new: `readPlaylistEntries…`, `findDefaultPlaylist…`).

Without a sound card, with a simulated `SimpleAudioPlayer` that blocks like the original (16 scenarios, all OK): auto-advance a → b → c and stop at the end; pause does not advance and play continues at the same position; stop does not advance; skip while playing starts exactly one new song; repeat starts again at the first song; shuffle + repeat plays every song once per round; a broken file gives a message; changing the playlist while playing stops without advancing; after 120 fast clicks exactly one playback thread is running. Step-by-step loading (6 more scenarios): playback can start after the first songs; auto-advance runs into songs that were added later; tracks for an old playlist are dropped; with shuffle every added song appears exactly once in the order. Please also test with real audio: `.\gradlew run`.

### Possible questions
- **Why is the thread started in the player and not in the GUI?** Play, Skip, Skip back and auto-advance all need it, and the console version could use it too. The sheet says so as well.
- **Why the number and not just a boolean?** A boolean "stopped" would be reset by the next play. With a number, an old thread that ends late can't be mistaken for the current one.
- **Why `Task` for loading but a normal `Thread` for playing?** The `Task` belongs to the GUI and is synchronised with the Application Thread (`setOnSucceeded`). The player is a business class and must not use JavaFX.
- **Why daemon threads?** So they don't keep the program running after the window is closed.
- **Why not `interrupt()` (VL 07) to end the playback thread?** `SimpleAudioPlayer.play()` catches the `InterruptedException` of its `Thread.sleep` and keeps waiting while the song plays. Only `pause()` makes it return. That's why the player pauses the audio and marks the thread as outdated with the number.
- **Why `updateValue` with a copy of the list?** `updateValue` hands the object to the Application Thread later. If it were the list that the task keeps filling, the GUI could read it while it is being changed.

---

## Entry 9 – Übung 8: Beans & Binding (2026-12-08)

### What the sheet asks
1. **Track information:** the player offers an observable property with the current track; the views register listeners and show the new track. Concurrent processes must not change the view directly.
2. **Playing time:** show it with a slider and a label. Variante 1: the player updates a time property every x ms. Variante 2: a `ScheduledService` in the GUI.
3. **State:** the player defines its states as an enum and offers a state property, so the GUI can react, e.g. when the last song is over (time 0, play icon).
4. Try binding at least for the playlist: synchronise your own playlist with the observable list of the UI model.

### How it is solved
**The player is a JavaFX bean** (`MP3Player`). Every value the GUI shows is a property, built with the **wrapper pattern from VL 08**: inside the class a `ReadOnly…Wrapper`, outside only the `ReadOnly…Property` (`getReadOnlyProperty()`). The GUI can observe the player but can only change it through its methods (`play()`, `skip()`, …).

| Property | Type | Who uses it |
|---|---|---|
| `currentTrackProperty()` | `Track` | `CoverPane` (title, artist, cover), `PlaylistView` (`:current` row) |
| `stateProperty()` | `PlayerState` (new enum `PLAYING`, `PAUSED`, `STOPPED`) | `ControlPane` (play/pause icon) |
| `positionProperty()` | ms, every 250 ms | `ProgressPane` (slider + label) |
| `lengthProperty()` | ms | `ProgressPane` (slider max, length label) |
| `shuffleProperty()`, `repeatProperty()` | boolean | `ControlPane` (toggle buttons in both views) |
| `volumeProperty()` | 0..1 | `VolumePane` (both views stay in sync) |
| `hasTracksProperty()` | boolean | `ControlPane`: play buttons disabled without tracks (`:disabled` icons) |
| `playlistProperty()` | `Playlist` | `PlaylistView` (name + binding of the list) |

**Track change – Variante 1 "Daten setzen":** `CoverPane` gets the new `Track` object and sets title, artist and cover with the setters of the labels/`ImageView`. This fits, because a track's data never changes.

**Playing time – Variante 1:** the player has one more thread, `MP3Player-Position`, that sets `position` every 250 ms while a song plays. Each change creates two `Integer` objects (old and new value), as the sheet mentions; that's fine for 4 changes per second. `close()` ends the thread with **`interrupt()`** (VL 07): here it works, because it is our own `Thread.sleep`.

**State:** `PLAYING` when a playback thread starts, `PAUSED` after `pause()`, `STOPPED` after `stop()`, after the last song (time 0 → the play icon comes back by itself), and when a file can't be played. Between two songs it stays `PLAYING` (no flicker).

**Thread safety – `FxThread.observe(property, action)` (new):** the properties are also changed from the playback and the position thread, and a `ChangeListener` runs in the thread that makes the change. Views may only be changed on the Application Thread, so `observe` puts every update into it with `Platform.runLater` (directly if already on it). It uses the value at the time the update runs, so quickly following changes from different threads can never show an old value. It also calls `action` once right away, so the display is correct from the start.

**Binding:**
- `Playlist` now keeps its tracks in an `ObservableList` (`FXCollections`). `PlaylistView` synchronises the `ListView` with it: `Bindings.bindContent(listView.getItems(), playlist.getTracks())` (and `unbindContent` when the playlist changes). Tracks that the step-by-step loading adds appear by themselves.
- `ProgressPane`: the time label is bound to the slider: `positionLabel.textProperty().bind(Bindings.createStringBinding(…, slider.valueProperty()))`. It also shows the time while you drag.
- `PlaylistView`: the loading status label is bound to the task (`statusProperty()`).

**The 200 ms `Timeline` is gone**, and so are all `update()` methods of the views. Nothing polls the player any more.

The business classes only use `javafx.beans` and `javafx.collections` (module `javafx.base`, no GUI classes). They still don't know views, controls or `Platform`.

### Also done
- **F8:** without tracks the play buttons are disabled.
- **F9:** seeking also works with the keyboard (arrow keys, Home, End on the slider).
- **F10:** `TrackCell` creates its labels once and only sets the texts in `updateItem` (cells are reused, VL 09).

### Tested
- The whole project compiles with JavaFX 21 without warnings; **12 unit tests** pass. New: the player reports track, state, length, shuffle, repeat, volume and playlist through its properties; a track added step by step is reported; `Playlist` reports new tracks through its `ObservableList`.
- Simulated playback: events in the order `track:a → PLAYING → track:b → STOPPED`; the position is reported and is 0 at the end; pause → `PAUSED`, stop → `STOPPED`; `close()` ends the position thread. The events really come from the threads `MP3Player-Wiedergabe` and `MP3Player-Position`, which is why `FxThread` is needed.
- Please test with real audio: `.\gradlew run` (time runs, play icon switches back after the last song, both views stay in sync).

### Possible questions
- **Why `ReadOnly…Wrapper`?** The GUI should only observe the player. If it could call `set()` on the property, it could change the state without the player's logic (e.g. set `PLAYING` without starting a thread).
- **Why `Platform.runLater` and not `bind()` from the player to a label?** A binding would change the label in the thread that changes the property, i.e. in the playback thread. JavaFX allows changes to the scene only on the Application Thread.
- **Why Variante 1 for the time?** The player knows the real position of the audio player; the GUI doesn't have to count along. The time stays correct after seeking or pausing.
- **Why may the business layer use `javafx.beans`?** It is the bean/property mechanism of Java (like `PropertyChangeSupport`), not GUI code. The model stays usable without a window, see the unit tests.
- **`ChangeListener` vs. `InvalidationListener`?** A `ChangeListener` gets the old and new value and is only called when the value really changes; an `InvalidationListener` only learns that the value is no longer valid.


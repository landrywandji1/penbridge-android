# PenBridge (Android)

PenBridge turns a Samsung Galaxy Tab (with S Pen) into a **wireless pen surface for a Windows PC**
over the local Wi-Fi. Draw on a shared whiteboard, annotate a PDF or image, use the tablet as a
pressure-sensitive graphics tablet, or mirror and control the PC desktop — all with the S Pen.

- **Platform:** Android 10+ (minSdk 29), Kotlin + Jetpack Compose + Material 3
- **Package / applicationId:** `ca.huprinsystems.penbridge`
- The Windows counterpart app is a separate project (`penbridge-windows`). This repo is the
  Android client only; both sides share the wire protocol described below.

## What it does

| Mode | What it does |
|------|--------------|
| **Whiteboard** | Full-screen canvas with Pen / Marker / Highlighter / Eraser / Laser, 4 colors, width slider, undo / redo / clear, multiple pages, and PNG export. Strokes render locally and stream live to the PC. |
| **Document mode** | Inside the whiteboard, open a **PDF or image** (png / jpg / webp) and draw on top of it — so you can share just one window in a call instead of your whole screen. Pages render on the tablet and are sent to the PC as images; ink streams live. |
| **Graphics tablet** | The whole screen becomes a pen pad that drives the PC pointer (hover / down / move / up with pressure). Nothing is drawn on the tablet except a faint cursor dot. |
| **Mirror** | Shows the PC desktop (JPEG frames over a second TCP channel) and lets you drive the mirrored monitor with the S Pen. |

## How to connect

1. Launch the PenBridge server app on your Windows PC (same Wi-Fi network as the tablet). It shows
   its **IP address** and a **6-digit pairing code**.
2. Open PenBridge on the tablet, type the IP and the code, and tap **Connect**.
3. Pick a mode. The Home screen shows the connected PC name and live latency in milliseconds.

The tablet connects to the PC over plain TCP on **port 7788** (control). Mirror mode opens a second
connection on **port 7789** (video) for the desktop image stream.

## Updates

**Settings → About → Check for updates** fetches
`https://github.com/landrywandji1/penbridge-android/releases/latest/download/version.json`
and compares its `versionCode` with the installed build. If a newer release exists, the app offers
to download the APK and launch the system installer (via a `FileProvider`). Installing requires the
one-time "install unknown apps" permission that Android prompts for.

`version.json` and the renamed APK (`PenBridge-1.0.<N>.apk`) are published automatically to each
GitHub Release by CI.

## Wire protocol (PenBridge v1)

- **Transport:** plain TCP. The Windows app is the **server**; Android is the **client**.
  Control channel: port **7788**. Mirror video channel: port **7789**.
- **Framing (control):** newline-delimited compact JSON — one object per line, UTF-8, `\n`.
- **Framing (video, PC → Android):** `[uint32 big-endian length][jpeg bytes]`, repeated.
- **Coordinates** are normalized floats `0.0..1.0` (x left→right, y top→bottom), relative to the
  displayed page / board / desktop rect — **not** the whole screen — so the PC can align everything.

Messages (field `t`):

```
Android→PC on connect:  {"t":"hello","code":"482917","device":"<model>","ver":"1.0.0"}
PC→Android:             {"t":"welcome","pc":"LANDRY-PC","ver":"1.0.0"}  |  {"t":"deny","reason":"bad_code"}
Android→PC:             {"t":"mode","mode":"whiteboard"}   // whiteboard | graphics | mirror | home

Whiteboard:
  {"t":"stroke_start","id":123,"tool":"pen","color":"#111111","page":0}   // tool: pen|marker|highlighter|eraser
  {"t":"pts","id":123,"p":[[0.12,0.34,0.8],[0.13,0.35,0.9]]}             // [x, y, pressure]
  {"t":"stroke_end","id":123}
  {"t":"clear","page":0}   {"t":"page","page":1}   {"t":"undo"}
  {"t":"laser","x":0.5,"y":0.5}   {"t":"laser_off"}

Document mode:
  {"t":"doc_open","name":"lecture.pdf","pages":12}
  {"t":"doc_page","page":0,"w":1240,"h":1754,"fmt":"jpeg","img":"<base64 jpeg of the page>"}
  {"t":"page","page":1}            // switch current page
  {"t":"doc_close"}               // back to blank whiteboard

Graphics tablet / Mirror pen:
  {"t":"pen","phase":"hover|down|move|up","x":0.5,"y":0.5,"pr":0.0,"tilt":0,"btn":0}

Keepalive:
  {"t":"ping","ts":<ms>}  ↔  {"t":"pong","ts":<ms>}   // round-trip time drives the latency readout
```

## Build

The app builds entirely with Gradle; no manual Android Studio steps are required.

```bash
./gradlew assembleDebug assembleRelease
```

- Gradle 8.11.1 · AGP 8.7.3 · Kotlin 2.0.21 · Compose BOM 2024.12.01
- compileSdk / targetSdk 35 · minSdk 29 · Java 17
- `versionCode` is the git commit count; `versionName` is `1.0.<versionCode>`.
- The release build is **unsigned** (fine for sideload testing). CI builds both variants on every
  push to `main` and publishes a GitHub Release with the APK and `version.json`.

## Project layout

```
app/src/main/java/ca/huprinsystems/penbridge/
├── MainActivity.kt                 entry point
├── net/Protocol.kt                 wire-format builders/parsers
├── net/PenBridgeClient.kt          control-channel TCP client (handshake, outbox, ping)
├── net/VideoClient.kt              mirror video-channel client (JPEG frame reader)
├── update/Updater.kt               version.json check + APK download/install
├── prefs/AppPrefs.kt               persisted settings
├── vm/ConnectionViewModel.kt       connection, navigation, stream helpers
└── ui/
    ├── PenBridgeApp.kt             screen router
    ├── theme/Theme.kt
    └── screens/                    Connect, Home, Whiteboard (+ document mode), Graphics, Mirror, Settings
```

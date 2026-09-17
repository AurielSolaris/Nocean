# Nocean

**All the notes, none of the cloud.**

Nocean is a pun on the infamous note-taking app *Notion*. It's a small, fast, fully offline rich-text notes app for Android, written in Kotlin with Jetpack Compose and wrapped in a frosted-glass UI.

<p align="center">
  <img src="docs/screenshots/01-list-ocean.jpg" width="240" alt="Notes list, Ocean theme">
  <img src="docs/screenshots/02-editor-ocean.jpg" width="240" alt="Rich text editor with an inline image">
  <img src="docs/screenshots/03-fonts-ocean.jpg" width="240" alt="Google Fonts picker">
</p>

## Features

- **Rich text:** H1 / H2 / H3 headings, **bold**, *italic*, and a font per text range
- **Google Fonts, offline:** Inter, Lora, Playfair Display, DM Serif Display, Nunito, Oswald, Caveat and Geist Mono are bundled in the APK, so no network or Play Services are needed
- **Inline media:** insert images, videos and audio. Tap one to open a full-screen viewer with pinch-zoom, or a player with glass transport controls
- **Zip import / export:** back up every note and its media to a single `.zip` and restore it on any device. On import, a note only replaces an existing one if it's newer
- **Share:** send a note's text to any app, or share text *into* Nocean from other apps to save it as a new note
- **Note info:** word, character and paragraph counts, media totals, and created/edited dates
- **Three themes:** Ocean, Pepper and Cherry, switched from the ⋯ menu
- **Fully offline and private:** the app has no `INTERNET` permission, and all data stays in app-private storage

## Themes

| Ocean | Pepper | Cherry |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01-list-ocean.jpg" width="220" alt="Ocean theme"> | <img src="docs/screenshots/05-list-pepper.jpg" width="220" alt="Pepper theme"> | <img src="docs/screenshots/07-list-cherry.jpg" width="220" alt="Cherry theme"> |
| <img src="docs/screenshots/02-editor-ocean.jpg" width="220" alt="Ocean editor"> | <img src="docs/screenshots/06-editor-pepper.jpg" width="220" alt="Pepper editor"> | <img src="docs/screenshots/08-editor-cherry.jpg" width="220" alt="Cherry editor"> |

- **Ocean:** IBM Carbon blues (Blue 60 `#0F62FE`) over zinc neutrals. Follows system light/dark.
- **Pepper:** the red theme from [PeppertinoCSS](https://www.npmjs.com/package/@auriel/peppertino) (`hsl(356 99% 46%)`, with an amber → coral gradient). Follows system light/dark.
- **Cherry:** Solarized Light with the yellow swapped for pastel and solid pink. Always light.

UI type is **Inter**, with **Geist Mono** (an SF Mono-style monospace) for metadata.

<p align="center">
  <img src="docs/screenshots/04-info-ocean.jpg" width="240" alt="Note info page">
  <img src="docs/screenshots/09-viewer-ocean.jpg" width="240" alt="Image viewer">
</p>

## Requirements

| | |
| --- | --- |
| Min SDK | 29 (Android 10) |
| Target SDK | 36 (Android 16) |
| Compile SDK | 37 |
| Toolchain | JDK 21, Gradle 9.4.1 (wrapper), AGP 9.2.1, Kotlin 2.4.10 |

On Android 12 and newer, glass surfaces use a real backdrop blur via [Haze](https://github.com/chrisbanes/haze). Android 10–11 get a translucent tint instead.

## Build

```bash
# Debug build
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Release build (R8-minified, about 4 MB)
./gradlew :app:assembleRelease
```

The release build type signs with the debug key so it installs out of the box. Set up your own signing config before distributing it.

## How it works

```
app/src/main/java/app/auriel/nocean
├── MainActivity.kt          App shell, screen transitions, theme persistence, incoming shares
├── data/
│   ├── Models.kt            Note / RichBody / SpanData, the on-disk format
│   ├── NoteRepository.kt    JSON-per-note storage, media import, cleanup of unused media
│   └── ZipBackup.kt         .zip export / import (zip-slip safe)
├── editor/
│   ├── RichEditText.kt      Span-based rich text editor (typing attributes, headings, media)
│   ├── Spans.kt             Bold / Italic / Font / Heading / Media spans
│   ├── MediaRenderer.kt     Async, cached inline previews
│   └── NoteFonts.kt         Bundled Google Fonts catalog
└── ui/                      Compose screens, glass components, themes
```

**Storage format.** Each note is a JSON file holding plain text plus a list of style ranges:

```json
{
  "id": "…", "title": "Harbor journal",
  "body": {
    "text": "Evening at the pier\nThe water turned copper…",
    "spans": [
      { "type": "heading", "start": 0, "end": 19, "value": "1" },
      { "type": "bold", "start": 40, "end": 46 },
      { "type": "font", "start": 120, "end": 175, "value": "lora" },
      { "type": "image", "start": 176, "end": 177, "value": "3f2c….png", "label": "sunset.png" }
    ]
  },
  "createdAt": 1789600000000, "updatedAt": 1789600000000
}
```

Media sits in the text as a single object-replacement character (`U+FFFC`) with a media span on it. The file itself lives in the app's `media/` folder.

**Backup layout.**

```
nocean-backup-2026-09-17.zip
├── manifest.json
├── notes/<id>.json
└── media/<file>
```

### Performance

Nocean is tuned to stay smooth on modest hardware (about 4 GB RAM, 4 cores / 8 threads):

- Media previews decode off the main thread, at most two at a time, at display width. They're shared through an LRU cache capped at ⅛ of the heap, and rounded corners are drawn at draw time rather than by copying bitmaps.
- Video thumbnails use scaled frame extraction, and the full-screen viewer uses hardware bitmaps.
- The animated backdrop updates at about 15 fps, which looks identical to 60 fps for such slow motion and means the glass blur recomputes a quarter as often. It pauses when the app is in the background.
- Each keystroke only touches the spans near the edit, and heading normalization is skipped when a note has no headings.
- Release builds are shrunk with R8 (roughly 64 MB debug → 4 MB release).

## License

[MIT](LICENSE) © 2026 Auriel. Bundled fonts are licensed under the [SIL Open Font License](app/src/main/assets/licenses/OFL.txt).

# Nocean

**All the notes, none of the cloud.**

Nocean is a pun on the infamous note-taking app *Notion*. It's a small, fast, fully offline rich-text notes app for Android, written in Kotlin with Jetpack Compose and wrapped in a frosted-glass UI.

<p align="center">
  <a href="https://f-droid.org/packages/app.auriel.nocean/">
    <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="70">
  </a>
</p>

<p align="center">
  <a href="https://f-droid.org/packages/app.auriel.nocean/"><img src="https://img.shields.io/f-droid/v/app.auriel.nocean?logo=f-droid&label=F-Droid" alt="Version on F-Droid"></a>
</p>

<p align="center">
  <img src="docs/screenshots/01-list-ocean.jpg" width="240" alt="Notes list, Ocean theme">
  <img src="docs/screenshots/02-editor-ocean.jpg" width="240" alt="Rich text editor with an inline image">
  <img src="docs/screenshots/03-fonts-ocean.jpg" width="240" alt="Google Fonts picker">
</p>

## Install

Download Nocean for Android 10 or newer from [F-Droid](https://f-droid.org/packages/app.auriel.nocean/) or [GitHub Releases](https://github.com/AurielSolaris/Nocean/releases/latest). The two channels use different signing keys, so update from the same channel you installed from.

[Version 0.2.3](https://github.com/AurielSolaris/Nocean/releases/tag/v0.2.3) removes the “View network connections” permission that WorkManager added in 0.2.2. Scheduled ZIP backups are still available. See [issue #4](https://github.com/AurielSolaris/Nocean/issues/4).

## Features

- **Rich text:** H1 / H2 / H3 headings, **bold**, *italic*, and a font per text range
- **Google Fonts, offline:** Inter, Lora, Playfair Display, DM Serif Display, Nunito, Oswald, Caveat and Geist Mono are bundled in the APK, so no network or Play Services are needed
- **Inline media:** insert images, videos and audio. Tap one to open a full-screen viewer with pinch-zoom, or a player with glass transport controls
- **Zip import / export:** back up every active note and its media to a single `.zip` and restore it on any device. On import, a note only replaces an existing one if it's newer
- **Pinned notes:** long-press a card to pin it to the top of the list, unpin it, or move it to Trash. Pinning doesn't change the note's edited date
- **Trash** — Open More → Trash and tap a note to restore it or delete it forever. Notes and attachments stay in Trash until you remove them. ZIP backups exclude Trash.
- **Three ways to search:** plain substring, fuzzy subsequence matching (`hrbrjrnl` finds *Harbor journal*), or a case-insensitive regular expression. Tap the badge in the search field to cycle; the choice is remembered, and an incomplete pattern is reported inline instead of silently matching nothing
- **Share:** send a note's text to any app, or share text *into* Nocean from other apps to save it as a new note
- **Note info:** word, character and paragraph counts, media totals, and created/edited dates
- **Four themes:** Ocean, Pepper, Cherry and Tokyo Night, switched in Settings, plus an Auto / Light / Dark toggle
- **Fully offline and private.** As of 0.2.3, Nocean requests neither `INTERNET` nor `ACCESS_NETWORK_STATE`. Notes stay in app-private storage unless you share or back them up.

## Settings

Open **⋯ → Settings** from the notes screen.

| Section | Options |
| --- | --- |
| Appearance | Grid or list, text size for notes and cards, card date format, theme and colour mode |
| Behaviour | Sort by last edit, creation date or title. Pinned notes stay first. Enable **Ask before saving** to choose Save or Discard when leaving a note. |
| Content density | Set the maximum number of lines in each card title and preview. |
| Backup | Export or import ZIP files, or enable automatic backups in a folder you choose. |
| About | Check the installed version, license and GitHub project. |

Autosave is on by default. With **Ask before saving** enabled, edits stay in memory until you save. Android may discard unsaved changes if it stops the process.

Automatic backups are optional. Choose every 6 or 12 hours, daily or weekly, and keep between 1 and 30 archives. Android controls the exact timing. After a successful backup, Nocean rotates only its own automatic archives in the selected folder. Manual exports stay untouched. ZIP files include media and exclude Trash. Choose a local folder for offline storage.

## Themes

| Ocean | Pepper | Cherry | Tokyo Night |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-list-ocean.jpg" width="200" alt="Ocean theme"> | <img src="docs/screenshots/05-list-pepper.jpg" width="200" alt="Pepper theme"> | <img src="docs/screenshots/07-list-cherry.jpg" width="200" alt="Cherry theme"> | <img src="docs/screenshots/10-list-tokyo.jpg" width="200" alt="Tokyo Night theme"> |

- **Ocean:** IBM Carbon blues (Blue 60 `#0F62FE`) over zinc neutrals. Light and dark.
- **Pepper:** the red theme from [PeppertinoCSS](https://www.npmjs.com/package/@auriel/peppertino) (`hsl(356 99% 46%)`, with an amber → coral gradient). Light and dark.
- **Cherry:** Solarized Light with the yellow swapped for pastel and solid pink. Light only.
- **Tokyo Night:** the `night` variant of [tokyo-night-vscode-theme](https://github.com/enkia/tokyo-night-vscode-theme) — `#1a1b26` ground, `#7aa2f7` blue, `#bb9af7` magenta. Dark only, and its aurora is kept faint so the flat deep navy stays the point.

### Light and dark

<p align="center">
  <img src="docs/screenshots/02-editor-ocean.jpg" width="240" alt="Ocean editor">
  <img src="docs/screenshots/06-editor-pepper.jpg" width="240" alt="Pepper editor">
</p>

Settings → Appearance includes an **Auto / Light / Dark** toggle. Auto follows the system setting. Ocean and Pepper are drawn in both modes and honour it; Cherry is light-only and Tokyo Night is dark-only, so under those two the toggle is greyed out, shows that theme's fixed mode, and stops responding — the gold **i** beside it explains why. The stored choice is left alone and comes back when a dual-mode theme is selected again.

### Search

<p align="center">
  <img src="docs/screenshots/11-search-tokyo.jpg" width="240" alt="Fuzzy search in the Tokyo Night theme">
</p>

The badge in the search field cycles **ABC PLAIN → ~ FUZZY → .\* REGEX**:

| Mode | Matches | Order |
| --- | --- | --- |
| Plain | case-insensitive substring | pinned first, then selected sort order |
| Fuzzy | the query as a subsequence, the way a command palette does | ranked by how tightly the characters cluster, with a bonus for a title hit |
| Regex | `Regex(query, IGNORE_CASE)` against title and body | pinned first, then selected sort order |

In regex mode the field switches to a monospace face, and a pattern that doesn't compile yet shows the reason under the field rather than reading as "no matches".

UI type is **Inter**, with **Geist Mono** (an SF Mono-style monospace) for metadata.

<p align="center">
  <img src="docs/screenshots/08-editor-cherry.jpg" width="220" alt="Cherry editor">
  <img src="docs/screenshots/04-info-ocean.jpg" width="220" alt="Note info page">
  <img src="docs/screenshots/09-viewer-ocean.jpg" width="220" alt="Image viewer">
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

Release builds use the signing key configured in `keystore.properties` and fall back to the debug key when that file is absent. For the official signed APK, visit [GitHub Releases](https://github.com/AurielSolaris/Nocean/releases/latest).

## How it works

```
app/src/main/java/app/auriel/nocean
├── MainActivity.kt          App shell, screen transitions, theme persistence, incoming shares
├── NoceanApplication.kt     On-demand initialization of the backup scheduler
├── data/
│   ├── BackupWorker.kt      Scheduled ZIP exports and retention
│   ├── Models.kt            Note / RichBody / SpanData, the on-disk format
│   ├── NoteRepository.kt    JSON-per-note storage, media import, cleanup of unused media
│   └── ZipBackup.kt         .zip export / import (zip-slip safe)
├── editor/
│   ├── RichEditText.kt      Span-based rich text editor (typing attributes, headings, media)
│   ├── Spans.kt             Bold / Italic / Font / Heading / Media spans
│   ├── MediaRenderer.kt     Async, cached inline previews
│   └── NoteFonts.kt         Bundled Google Fonts catalog
└── ui/
    ├── SettingsScreen.kt     Appearance, behaviour, content density, backup and About
    ├── NoteSettings.kt       Display preferences and sorting
    ├── NoteSearch.kt         Plain / fuzzy / regex matching and ranking
    ├── Theme.kt              Four palettes, the light/dark resolution, glass and aurora
    └── …                     Compose screens and glass components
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
  "createdAt": 1789600000000, "updatedAt": 1789600000000,
  "pinned": true
}
```

`pinned` defaults to `false`, so notes written by 0.1.0 load unchanged.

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

## Code contributors

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" width="14.28%"><a href="https://github.com/AurielSolaris"><img src="https://github.com/AurielSolaris.png?size=100" width="100px;" alt="AurielSolaris"/><br /><sub><b>AurielSolaris</b></sub></a><br /><a href="https://github.com/AurielSolaris/Nocean/commits?author=AurielSolaris" title="Code">💻</a></td>
    </tr>
  </tbody>
</table>
<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->
<!-- ALL-CONTRIBUTORS-LIST:END -->

## Community ideas

- [@Lemon4-licking](https://github.com/Lemon4-licking) suggested [a dedicated Settings page](https://github.com/AurielSolaris/Nocean/issues/2), including the card density controls and scheduled backups introduced in [Nocean 0.2.2](https://github.com/AurielSolaris/Nocean/releases/tag/v0.2.2).
- [@Dune9201](https://github.com/Dune9201) suggested [Trash for deleted notes](https://github.com/AurielSolaris/Nocean/issues/1), introduced in [Nocean 0.2.1](https://github.com/AurielSolaris/Nocean/releases/tag/v0.2.1).

## License

[MIT](LICENSE) © 2026 Auriel. Bundled fonts are licensed under the [SIL Open Font License](app/src/main/assets/licenses/OFL.txt).

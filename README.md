# LiteForm

**LiteForm** is an offline-first Android toolkit for images, PDFs, and text.
All file processing happens on your device and your files are **never uploaded**.
The only network use is the optional update notifier, which contacts GitHub
Releases to check whether a newer LiteForm exists. LiteForm never downloads
or installs APKs itself — updates are downloaded and installed by you,
manually, through the browser.

Download the latest build from [GitHub Releases](https://github.com/Rkjbad50/LiteForm/releases).

## Features

| Tool | What it does |
| --- | --- |
| **Image Compress** | Shrink photos to a target size (min/max KB), quality, or max dimensions; JPEG / WebP / PNG / Same format, optional EXIF keep |
| **Image Convert** | Convert between JPEG, PNG, WebP (lossy & lossless) with resize modes (keep, exact pixels, percent, fit-box), aspect-ratio lock, and DPI |
| **Images to PDF** | Build PDFs from photos — A4 / Letter / fit-to-image, portrait/landscape, margins, fit modes, quality presets, optional size limit, page reorder/rotate, plus an in-app CameraX camera |
| **PDF Compress** | Reduce PDF size (image downscale / re-encode, metadata strip, rasterize modes) while keeping text sharp, with an optional target KB |
| **PDF Unlock** | Remove a password from a PDF you can open, or add password protection (`StandardProtectionPolicy`) |
| **PDF N-up** | Place 2, 4, 6, 9 or more pages per sheet — A4/Letter, margins/gaps, borders, page ranges, duplex-friendly order, inverted colors, page numbers, print support |
| **Text Tools** | Paste text, load a `.txt` file, or extract text from a PDF — then convert to **Markdown** (heading/list auto-detect) or **JSON** (lines / numbered paragraphs), copy or save output |

> Exam Presets (sample SSC / IBPS photo & signature size checks, `assets/presets.json`)
> exist in the codebase but are intentionally not linked from the Home screen in v1.0.0.

Outputs are saved to **`Downloads/LiteForm`** on your device, and every result
screen supports open / share / save-again.

### Update notifier

LiteForm checks the latest [GitHub Release](https://github.com/Rkjbad50/LiteForm/releases)
**in the background, at most once every 24 hours**, on the first cold start of
the day. It never pops up a dialog on its own: if a newer version exists, only
a passive **Update** pill appears on the Home bar — tapping it shows the
release notes + download size and opens the release page in your browser,
where you download and install the APK yourself. Navigating back to Home
never re-triggers a check. **About → Check for updates** checks immediately on
demand. LiteForm itself never downloads an APK and holds no install permission.

## Privacy

- All file processing is on-device; user files are never uploaded anywhere.
- `INTERNET` is used **only** by the update notifier (GitHub Releases API version check — no APK download, no uploads).
- `CAMERA` is requested only for the optional in-app camera (Images to PDF).
- LiteForm holds **no** install permission and never installs anything itself; updates are installed manually by the user from the browser download.
- Files are read via the Android photo picker / document picker and written via MediaStore.

## Tech stack

| Component | Version |
| --- | --- |
| Kotlin / Compose compiler | 2.0.21 |
| Android Gradle Plugin | 8.7.3 |
| Jetpack Compose (BOM) | 2024.09.02 (Material 3) |
| Navigation Compose | 2.8.1 |
| PDFBox-Android | 2.0.27.0 |
| CameraX | 1.3.4 |
| Kotlinx Coroutines | 1.9.0 |
| compileSdk / targetSdk / minSdk | 34 / 34 / 26 |
| Java | 17 |

## Architecture

Clean MVVM per feature, with a pure-ish engine layer (`engine/`) separated from
Android UI (`feature/*Screen.kt` + `*ViewModel.kt`):

```
app/src/main/java/com/liteform/app/
├── MainActivity.kt        # single-activity entry point
├── NavGraph.kt            # routes for all tools
├── Theme.kt               # LiteForm design system (light/dark tokens)
├── core/
│   ├── files/             # FilePicker, FileSaver (MediaStore), FileInfo, CameraCapture
│   ├── ui/                # ToolScaffold, FilePickerCard, ResultCard, ProgressSheet, SizeRuler…
│   ├── update/            # UpdateChecker (GitHub Releases version check + browser link), version compare
│   └── work/              # ToolRunner (progress/cancellation), ToolResult, ProgressState
├── engine/
│   ├── image/             # ImageCompressor, ImageConverter, ImageResizer
│   ├── pdf/               # ImagesToPdf, PdfCompressor, PdfNUp, PdfUnlocker, PdfBoxInit
│   └── text/              # PdfTextExtractor, TextToMarkdown, TextToJson
├── feature/               # home, imagecompress, imageconvert, imagetopdf (+camera),
│                          # pdfcompress, pdfunlock, pdfnup, texttools, presets
└── presets/               # ExamPreset model + PresetRepository (assets + user presets)
```

Long-running work runs through `ToolRunner` with progress reporting and
cancellation (partial outputs are cleaned up). Release builds are minified
with R8 + resource shrinking (PdfBox/CameraX keep rules in `app/proguard-rules.pro`).

## Build

Requirements: JDK 17 and the Android SDK (API 34).

```bash
# Unit tests (27 tests: image compressor/resizer, PDF N-up ranges, text engines, updater version + 24h-throttle logic)
./gradlew testDebugUnitTest

# Debug APK
./gradlew assembleDebug

# Release APK (signed if keystore.properties exists, otherwise unsigned)
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

### Signing the release build (optional)

Copy `keystore.properties.example` to `keystore.properties` and fill in your
own values (this file and `*.jks` keystores are git-ignored — never commit them):

```properties
storeFile=keystore/liteform-release.jks
storePassword=your-store-password
keyAlias=liteform
keyPassword=your-key-password
```

Create a keystore once with:

```bash
keytool -genkeypair -v -keystore keystore/liteform-release.jks -alias liteform -keyalg RSA -keysize 2048 -validity 10000
```

The GitHub release APKs are signed with the maintainer's LiteForm release key
(certificate DN `CN=LiteForm, OU=Mobile, O=LiteForm, L=India, ST=IN, C=IN`).
Note: v1.0.1 is signed with a new LiteForm key — if you installed v1.0.0
(signed with the previous key), uninstall it first before installing v1.0.1.

## Installation

Download `LiteForm-v1.0.3.apk` from the [v1.0.3 release](https://github.com/Rkjbad50/LiteForm/releases/tag/v1.0.3),
allow installs from your browser/files app, and open the APK.
Package: `com.liteform.app` · Version: `1.0.3` (versionCode 4) · Size: ~10.5 MB

## License

MIT — see [LICENSE](LICENSE).

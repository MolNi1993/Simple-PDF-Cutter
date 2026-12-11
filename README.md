<p align="center">
  <img src="docs/icon.png" width="112" alt="PDF Cutter app icon">
</p>

<h1 align="center">Simple PDF Cutter</h1>

<p align="center">
  <b>Turns scanned two-page book spreads into a clean single-page PDF – offline and lossless.</b><br>
  Gutter detection · Lossless · Batch processing · 11 languages
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

When a book is scanned two pages at a time, every PDF page shows a whole spread. PDF Cutter finds the
gutter on each spread and splits it into two separate pages. Covers and other portrait pages stay as
they are. The scans are not re-encoded, so the quality stays exactly the same.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 11 or later.

## Screenshots

<p align="center">
  <img src="docs/screenshots/en/1_main.png" width="260" alt="Main screen with progress">
  <img src="docs/screenshots/en/2_settings.png" width="260" alt="Settings">
  <img src="docs/screenshots/en/3_language.png" width="260" alt="Language selection on first start">
</p>

## Features

- **Automatic spread detection:** landscape pages count as spreads, portrait pages stay single. You can
  also split every page.
- **Gutter detection:** the app looks for the fold line, the shadow of the fold and the text-free gap in
  the middle of the page, and learns where the gutter usually lies in the document. The gutter does not
  have to be exactly in the middle. Alternatively, split exactly in the middle.
- **Lossless:** each half is a new page with the same content and a different visible area. Every scan
  image is stored only once, so the file hardly grows. Page rotation (0°/90°/180°/270°) is handled.
- Bookmarks and metadata are kept. Files protected by an owner password are saved without protection;
  files that need a password to open are skipped with a message.
- **Preview and correction:** the eye icon shows all pages with the planned cut line. Tap a page to turn
  splitting on or off or to move the cut.
- **More options:** right-to-left reading order, “never split” and “always split” page lists
  (`1-2, 58`, `40-`, `-3`, `last`), trim dark scanner borders, remove blank pages, overlap at the gutter.

## Choosing files

- Single file, several files, a whole folder (optionally with subfolders) or a Markdown list of paths.
- Every new selection is **added** to the list; duplicates appear only once. The list survives a restart.
- PDFs can also be sent from other apps via “Share” or “Open with”.

## Output

- Choose a permanent output folder, or save each new file next to its source.
- File name: original name + suffix (default `_einseitig`, changeable). Existing files are never
  overwritten; the new file gets “(2)”, “(3)” and so on.

## Progress and background work

- Progress bar with **percentage, elapsed time and estimated remaining time**. The estimate is smoothed,
  so it does not jump when files differ in size.
- Processing continues as a foreground service with the screen off or in other apps (within Android’s
  6-hour limit for such services). The notification shows the progress and has a Stop button.
- **Interrupted jobs:** if Android stops the app in the middle of a job, the next start offers
  **Resume**. Finished files are skipped and a half-written output file is deleted.
- **Reset** clears the file list, results and corrections. **Exit** closes the app completely and stops a
  running job cleanly first.

## Language

The first start shows a language screen (English is preselected). Later you can change the language in
**Settings → Language** (the list is collapsed). Available: English, German, Chinese (Mandarin,
simplified), Hindi, Spanish, French, Arabic (Modern Standard), Bengali, Portuguese, Russian and Urdu.
Arabic and Urdu are shown right to left.

## Debug log

Each app start writes its own text file (menu ⋮ → Debug logs: view, save, share, delete). Logging is on
for the first 24 hours after installation, afterwards only for the first minute after each app start.
In **Settings** you can turn it on immediately, set the number of minutes after each start, or log
permanently. Crashes are always logged. The log stays on the device unless you share it.

## Privacy

The app has **no internet permission**. All libraries are inside the APK, and nothing leaves the device.

## Building

Requirements: JDK 17 or later, Android SDK 35 with Build-Tools 35.0.0. Put `sdk.dir=…` into
`local.properties` (Android Studio does this for you).

```
./gradlew assembleGithubRelease     # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest   # unit tests
```

To sign the release APK, create `signing/release-signing.properties` with `storeFile`, `storePassword`,
`keyAlias` and `keyPassword` (PKCS12), or set the environment variables `PDFCUTTER_KEYSTORE`,
`PDFCUTTER_STORE_PASS`, `PDFCUTTER_KEY_ALIAS` and `PDFCUTTER_KEY_PASS`. Without them the release APK
is unsigned.

Project layout:

- `app/src/main/java/app/pdfcutter/core` – platform-independent splitting logic (analysis, plan, PDF output)
- `…/work` – foreground service, processing, job journal for resuming
- `…/ui` – Jetpack Compose screens
- `desktop-test/`, `desktop-test-android/` – desktop test programs for the core logic
- `tools/gen_strings.py` – generates the 11 `strings.xml` files from `tools/strings/*.py`

## Third-party software

PDFBox-Android 2.0.27.0 (Apache License 2.0) with Bouncy Castle 1.72 (Bouncy Castle licence),
AndroidX, Jetpack Compose and Kotlin (Apache License 2.0), Material Design icons (Apache License 2.0)
and the Octicon “markdown” (MIT). The notices are included in the APK under
`assets/licenses/THIRD_PARTY.txt`.

## License

PDF Cutter is licensed under the [Apache License 2.0](LICENSE).

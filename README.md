# To:Petey_F

A private, offline Android app that converts documents to PDF — entirely on-device, with no
storage permissions and no network access.

## Features

- **TXT / LOG / CSV / TSV → PDF** with charset auto-detection (UTF-8/16 with BOM, UTF-8,
  Latin-1 fallback).
- **Markdown → PDF** — headings, bold/italic, inline code, code fences, lists, blockquotes,
  links, horizontal rules.
- **DOCX → PDF** — paragraphs, bold/italic/underline, font sizes, alignment, headings,
  bullet lists, line/page breaks and tables. Embedded images are not rendered yet (a warning
  is shown instead of silently dropping them).
- **RTF → PDF** — bold/italic/underline, font sizes, alignment, spacing, unicode escapes,
  page breaks; metadata destinations are skipped.
- **HTML → PDF** — rendered by an offscreen WebView and paginated into the page geometry.
- **Images → PDF** — JPG/JPEG/PNG/WEBP/GIF/BMP, one page per image, EXIF rotation honored,
  several images can be combined into a single PDF.
- **Batch conversion** — pick many files at once, save into a folder; one failed file does
  not stop the others.
- **Conversion history** — persisted locally, with open/share/delete per entry.
- **Per-conversion options** — page size (A4/Letter/Legal), orientation (auto/portrait/
  landscape), margins, base font size, page numbers. Defaults configurable in Settings.

## Privacy

- No INTERNET permission. Documents never leave the device.
- No storage permissions: files are read and written through the Storage Access Framework.
- Temp files are written to the app cache and deleted after each conversion.

## Architecture

```
app/src/main/java/com/peteyf/topdf/
├── MainActivity.kt / HistoryActivity.kt / SettingsActivity.kt   # UI
├── ui/                                                          # RecyclerView adapters
├── data/                                                        # Prefs, conversion history
├── convert/                                                     # Conversion engine
│   ├── ConversionEngine.kt        # orchestration, temp-file handling, PDF validation
│   ├── ConverterRegistry.kt       # format → converter dispatch
│   ├── DocumentConverter.kt       # converter contract
│   ├── PdfComposer.kt             # shared paginated PDF writer (PdfDocument)
│   └── *PdfConverter.kt           # one engine per format
├── parse/                         # Markdown / DOCX / RTF readers
└── util/                          # charset detection, SAF helpers
```

New formats are added by implementing `DocumentConverter` and registering it in
`ConverterRegistry`; the pagination composer and UI are reused unchanged.

## Building

Open the project in Android Studio (Koala or newer), or:

```bash
./gradlew assembleDebug
```

- compileSdk 35, minSdk 26, targetSdk 35, Kotlin 2.0, AGP 8.7.
- Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Known limitations

- Legacy binary `.doc` files are detected but not converted (a clear error suggests
  re-saving as `.docx`) — reliable .doc parsing is not feasible without a heavy external
  parser.
- DOCX embedded images are skipped (reported as a warning).
- RTF conversion is best-effort for common formatting; exotic control words are ignored.
- PDF preview uses an external viewer via `ACTION_VIEW`.

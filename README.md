# Qirtas — قرطاس

<p align="center">
  <img src="docs/screenshots/icon.png" width="96" height="96" alt="Paperbat icon">
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/01-home-empty.jpg" width="180" alt="Home screen">
  <img src="docs/screenshots/02-home-recent.jpg" width="180" alt="Home with a recent document">
  <img src="docs/screenshots/03-tools.jpg" width="180" alt="Tools list with the open document">
  <img src="docs/screenshots/04-settings.jpg" width="180" alt="Settings">
</p>


Offline PDF studio for Android. Everything happens on the phone: no account, no upload, no network
call except the update check you trigger yourself.

## What it does

- Read and edit PDFs: change existing text in place, replace or remove embedded images, add text,
  sticky notes, highlights, freehand ink, stamps, watermarks, signatures and redactions.
- Organise: merge, split, burst, rotate, reorder, duplicate, delete and insert pages, crop margins,
  compress, headers/footers, page numbers and Bates numbering.
- Convert: Word (.docx), Markdown, HTML, PNG/JPEG at a chosen DPI, images to PDF, and four built-in
  templates (invoice, résumé, meeting notes, flyer).
- Secure: PDF 2.0 AES-256 password protection, unlock, true content-stream redaction, metadata
  sanitising, AcroForm filling.
- Review: visual compare with a pixel diff, 0–100 preflight audit, bookmarks, text extraction,
  offline document summary, and cross-file search in PDF Spaces.

## Build

The PDF engine is Rust and compiles into `libqirtas_core.so` for arm64-v8a, armeabi-v7a and x86_64;
the interface is Kotlin + Jetpack Compose.

```sh
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o android/app/src/main/jniLibs build --release -p pdf-jni
gradle -p android assembleRelease
```

CI does both and publishes the signed APK: `.github/workflows/android.yml`.

## Layout

```
crates/pdf-core/    the PDF engine (rendering, editing, conversion, protection)
crates/pdf-jni/     JNI bridge: one entry point, JSON in and JSON out
android/            the Android app
FEATURES.md         every capability, and where it lives on Android
AUDIT.md            the control checklist and how it is verified
```

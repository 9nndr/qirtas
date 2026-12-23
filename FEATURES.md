# Feature inventory — every upstream capability, and where it lives on Android

This file is the checklist the port is measured against. It was written by reading the upstream
source (engine crate, the 30-command CLI, the 22-tool MCP server and the desktop UI), not from the
project README alone.

Legend

- **Ported** — the same engine code runs, with an Android screen in front of it.
- **Adapted** — the capability exists, but the Android equivalent of the desktop affordance is used.
- **Not applicable** — a desktop-only surface; the reason is given, and the capability itself is
  still reachable inside the app where it makes sense.

## 1. Document tools (the 34-tool desktop directory)

| # | Tool | Status | Where in the app |
| 1 | Edit PDF (in-place text & image editing) | Ported | Document screen → *Edit text* mode (tap a text line) and *Mark area* → replace/remove image |
| 2 | Add Text Box | Ported | *Mark area* → then tap the page and type, or the *Add text* tile |
| 3 | Sticky Note comment | Ported | *Note* mode → tap the page |
| 4 | Highlight | Ported | *Mark area* → Highlight |
| 5 | Freehand ink | Ported | *Draw* mode |
| 6 | Stamp (APPROVED / CONFIDENTIAL / DRAFT / PAID or custom) | Ported | *Mark area* → Stamp |
| 7 | Watermark | Ported | Tools → Watermark (text, opacity, size) |
| 8 | Insert image onto page | Ported | *Mark area* → Insert image |
| 9 | Export to Word (.docx) | Ported | Tools → Export to Word |
| 10 | Export to Markdown | Ported | Tools → Export to Markdown |
| 11 | Export to HTML | Ported | Tools → Export to HTML |
| 12 | Export pages to PNG / JPEG at a chosen DPI | Ported | Tools → Export pages as images |
| 13 | Images to PDF | Ported | Tools → Images to PDF (multi-select) |
| 14 | Create from template (invoice, resume, meeting notes, flyer) | Ported | Tools → Template |
| 15 | Combine / merge files | Ported | PDF Spaces and Tools → Combine files |
| 16 | Organize pages grid (reorder, rotate, duplicate, delete, insert blank, extract) | Ported | Organize screen |
| 17 | Split / extract page ranges | Ported | Tools → Split pages |
| 18 | Burst into N-page chunks | Ported | Tools → Split into chunks |
| 19 | Compress (light / balanced / extreme) | Ported | Tools → Compress |
| 20 | Crop margins | Ported | Tools → Crop margins |
| 21 | Insert blank A4 page | Ported | Tools → Insert blank page, Organize screen |
| 22 | Headers, footers, page numbers, Bates numbering | Ported | Tools → Headers, footers and Bates |
| 23 | Fill & sign (draw or type signature, /SMask transparency) | Ported | *Mark area* → Sign (signature studio draws or types) |
| 24 | Fill AcroForm fields | Ported | Tools → Fill forms |
| 25 | Protect with PDF 2.0 AES-256 | Ported | Tools → Protect with password |
| 26 | Unlock PDF | Ported | Tools → Unlock |
| 27 | Redact (true content-stream redaction) | Ported | *Mark area* → Redact |
| 28 | Sanitize hidden metadata (/Info + XMP) | Ported | Tools → Remove hidden metadata |
| 29 | Visual compare (pixel diff + text diff) | Ported | Tools → Compare files |
| 30 | Preflight print audit (0–100) | Ported | Tools → Preflight audit |
| 31 | Bookmarks / outline viewer | Ported | Tools → Bookmarks |
| 32 | Extract all text | Ported | Tools → Extract all text |
| 33 | PDF Spaces (cross-file search) | Ported | PDF Spaces screen |
| 34 | Offline document summary | Ported | Tools → Document summary |

Extra tools the desktop app also exposes outside the directory, all ported: document properties
(update /Info), find & replace across the document, in-place text editing with bold and colour,
and sample-document generation.

## 2. Desktop surfaces

| Surface | Status | Note |
| 30-command CLI | Adapted | Android apps are not driven from a shell. Every one of the 30 commands exists as a screen or an engine operation in the app; there is no shipped CLI binary because it would have nothing to talk to on the device. |
| 22-tool MCP server (stdio) | Not applicable | MCP is a stdio protocol for desktop agents; Android has no stdio server to attach to. All 22 operations are exposed to the app through the same engine functions. |
| Multi-tab document studio | Adapted | One document is open at a time, with recent files on Home and PDF Spaces for multi-file work. Tabs are a desktop window pattern; a phone shows one document. |
| Command palette (Ctrl+K) | Adapted | The All tools screen is searchable, which is the palette's job. |
| Keyboard shortcuts (Ctrl+O/Z/Y/S/F, V/H/T/U/S/D, arrows) | Adapted | Touch equivalents: mode chips, undo/redo buttons, page arrows, zoom buttons. Hardware-keyboard mapping is not wired in this build. |
| Presentation mode (F11) | Adapted | The page view is already full-screen; there is no separate presentation mode. |
| System tray, single-instance, `.pdf` association, drag & drop | Adapted | Tray and single-instance are Windows-only. `.pdf` association is ported through VIEW/SEND intent filters, and drag & drop becomes the system file picker and Android share sheet. |
| Atomic saves | Ported | The engine writes through a temporary file and renames, unchanged. |
| Session recovery | Adapted | Recent files persist; the app reopens the last document from there. |
| Dark / light theme, paper invert, 10 languages | Ported | Theme switch, invert toggle and the language list are in Settings; Arabic is added (11 languages). |
| 100% offline, zero telemetry | Ported | The only network call the app can make is the update check against our own repository, and it is a user action. |

## 3. Android additions (not in the desktop app)

- System share sheet for every export (Word, Markdown, HTML, images, text).
- "Save a copy" through the system document picker.
- Engine self-check screen (Settings → Engine self-check) that runs the whole pipeline on the device.
- Update check against this repository's releases only.

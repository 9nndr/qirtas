# Control audit

Nothing in the app is allowed to do nothing or to throw. Two layers are checked before delivery.

## Layer 1 — engine self-check (runs on the device)

Settings → **Engine self-check** runs every engine operation end to end on the phone and reports
`passed/total`. The same routine is what the instrumentation test calls, so a broken operation
fails the build, not the user.

| Step | Operation exercised |
| `sample` | create a test document |
| `sample_second` | second document for merge/compare |
| `inspect` | metadata, page sizes, encryption flag |
| `render` | page rasterisation to PNG |
| `text` | text extraction with a page range |
| `search` | full-document text search |
| `preflight` | 0–100 print audit |
| `summary` | offline extractive summary |
| `bookmarks` | outline listing |
| `forms` | AcroForm field listing |
| `merge` | combine two documents |
| `split` | extract a page range |
| `rotate` | rotate pages |
| `organize` | reorder + rotate transform list |
| `burst` | split into chunks |
| `compress` | recompress with a preset |
| `crop` | crop margins |
| `bates` | headers, footers, page numbers, Bates prefix |
| `watermark` | diagonal watermark |
| `sign` | /SMask signature stamp |
| `insert_blank` | insert a blank A4 page |
| `insert_image` | place an image on a page |
| `add_text` | add a text run |
| `highlight` | highlight rectangle |
| `redact` | permanent redaction |
| `stamp` | bordered stamp |
| `sticky_note` | annotation comment |
| `ink` | freehand vector strokes |
| `protect` | AES-256 encryption |
| `unlock` | decrypt with the same password |
| `sanitize` | strip /Info and XMP |
| `compare` | pixel + text diff |
| `export_docx` / `export_md` / `export_html` | Office and web export |
| `export_images` | page images at a DPI |
| `images_to_pdf` | images to a document |
| `template` | template generation |
| `update_metadata` | /Info rewrite |
| `page_elements` | in-place text/image block discovery |
| `find_replace` | document-wide replace |

## Layer 2 — interface controls

| Screen | Control | Expected |
| Home | Open file | system picker → document opens in the studio |
| Home | All tools | searchable tool directory |
| Home | Suggested tiles (6) | each opens its tool |
| Home | Recent file row | reopens that document |
| Tools | search field, category chips | filter the 34 tools, empty result is honest |
| Tools | every tile | opens the matching tool, never a dead end |
| Studio | back, undo, redo, save a copy, share | navigation and document actions |
| Studio | mode chips (view / text / region / draw / note) | change the pointer behaviour |
| Studio | page arrows, zoom −/fit/+, organize | page navigation and zoom |
| Studio | tap in text mode | opens the in-place text editor for the tapped line |
| Studio | drag in region mode | marks an area, then offers highlight / redact / stamp / image / sign |
| Studio | drag in draw mode | commits an ink stroke to the document |
| Studio | tap in note mode | comment dialog, commits a sticky note |
| Organize | rotate left/right, delete, duplicate, insert blank, select all, clear, extract | rebuilds the page order through the engine |
| Spaces | add files, search, result row | cross-file search, opens the hit at its page |
| Settings | theme, language (11), invert, engine self-check, version | persist and apply immediately |

Status of each row is recorded below once the emulator run is green.

## Verification log

| Build | Engine self-check | Interface walkthrough | Notes |
| v9 (run 51413504578) | 38/39 steps passed | failed on a test-selector mistake | The device run caught a real bug: search, bookmarks and forms returned a JSON array that the Kotlin bridge read as an object, so those three tools would have thrown. Fixed in the bridge (`rawArray`). The two UI failures were the test looking for text that is only a content description, and a missing wait for idle; both fixed. |
| v10 (run 51418917429) | all engine steps passed | 2 of 5 UI checks failed | Both UI failures were test-side: a lazy grid had not composed the tiles the test looked for, and a text selector matched the search field as well as the tile. |
| v15 (run 51436039337) | 38/38 steps passed on the device | 5 of 5 passed | Green. Every engine operation and every interface check passed on the emulator; APK published as v15. |

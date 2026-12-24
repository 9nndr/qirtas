# Findings from the deep review

Commit `ac6137d`. Every claim below was produced by a test that reads the real result, not by a
button that answered. The two suites are green on Android 11 and Android 14 on this commit:
audit run 51672872581, tool walk run 51672868947.

## What was reviewed, and what it checks

**The tool walk** (34 tools). Each tool is opened, filled with realistic input, applied, and then
the *output* is opened and measured: the typed line is read back out of the text layer, the
highlight is measured as a percentage of the line it covers, the stamp is measured as a share of
the marked area, the exported .docx is opened and searched for the page text, the exported PNGs are
decoded, the split file is counted, the compressed file is weighed and its pages counted, the
protected file is checked for encryption and for refusing its text without the password, the
redacted text is checked to be *gone from the text layer*, the merged file's page count is added up
from its inputs.

**The audit** (five groups). Real documents of every awkward kind, every screen and state, rotation
and process recreation, a 220-page document under memory pressure, and the Arabic interface.

## Defects found and fixed

Each one was found by reading the code against the requirements or by a test that failed, and each
fix is in this commit.

1. **Three tool dialogs crashed the app on open.** Forms, bookmarks and extract-text nested a
   scrolling list inside a dialog that already scrolls. Compose throws on that. Fixed.
2. **Most tools were a dead end with no document open.** Compress, crop, watermark, protect, split,
   burst, insert blank, the exports, preflight, bookmarks, extract text, summary, forms and compare
   opened a form whose Apply could never work, with no way to open a file from there. They now offer
   the file first and come back as themselves.
3. **Unlock could never work at all.** It is the one tool whose whole job is a file the reader
   cannot open, and it waited for that file to be open first. It now takes the file, then the
   password, then opens the copy it writes. This is the case the audit caught on Android 11.
4. **The session was lost when the process died.** Backgrounding and returning dropped the document,
   the page and the zoom, back to the home screen. Document, page and zoom are now saved and
   restored; the test proves page 4 stays page 4.
5. **The render cache had no limit.** Every page drawn wrote an image into the cache and nothing
   ever deleted one; a 200-page document paged through would have filled the phone. Now capped at 24
   images per reader and 12 in the scrolling reader, oldest deleted first. Measured: paging a
   220-page file left 19 images, 1222 KB.
6. **The scrolling reader could hang forever.** Its render had no timeout and no message: a page
   that failed left a blank tile and no way out. It now gives up after 25 seconds and shows a retry
   that really retries.
7. **The page organiser held every thumbnail in memory.** It rendered one per page up front: 200
   pages meant 200 images. Thumbnails are now drawn only for tiles on screen, and the map is capped.
8. **Recent-file thumbnails were decoded on the main thread** on every redraw, which stutters a long
   list. Each is now decoded once, off the main thread.
9. **The command console had no timeout.** A command could run forever with no way out. It now stops
   after two minutes and says so.
10. **Burst, split, image export and document export ran on the main thread.** Burst on 200 pages
    writes a hundred files; while that ran the app was frozen, which on a phone ends in "not
    responding". They now run in the background with the progress spinner up, in a scope that
    belongs to the app rather than the dialog (the dialog closes the instant Apply is pressed, so a
    dialog-owned job would have been cancelled mid-write).
11. **Sharing a tool's result crashed the app.** Those tools write the file and then open the share
    sheet; the sheet was started from a context that is not the activity, which Android refuses.
    This is also why the sheet never actually opened before: the file was written, so every earlier
    run passed, and the share either failed silently or errored. The chooser now starts in its own
    task, and a failure after the work shows a message instead of taking the app down.
12. **The organiser deleted the wrong pages.** Selection was keyed by page number while the list was
    being reordered, so deleting one page could delete two. Selection is now keyed by position.
13. **"Combine" and "images to PDF" had a dead Apply button.** The picked list was a plain list that
    Compose could not observe, so the button never re-enabled. It is observable now.
14. **The recents list wrote a null where it meant a missing thumbnail**, which made the reader choke
    on its own list.
15. **Metadata that does not exist read as the word "null"** in a document's title.
16. **English was still leaking into the Arabic interface in seven places**: "Pages per file",
    "Bates #", the word count and read time in the summary, "fonts" and "images" in the preflight
    line, and "error:" and "tools:" in the console. All are Arabic now. The Arabic table has 197
    entries and the English table 197; the only value identical in both is the app name "Paperbat",
    which is meant to stay English.

## What the audit measured on Android 11 (and on Android 14)

- A 220-page document opens, takes ten page turns, opens the scrolling reader, compresses in 2 s
  (4 s on Android 14).
- Burst on the same 220-page file: 5 files of 50 pages in 2 s (9 s on Android 14), with the app
  usable while it wrote them.
- The render cache stays bounded: 19 files, 1222 KB on Android 11; 15 files, 912 KB on Android 14.
- Rotation keeps the document and the page (4 → 4).
- Every screen state reached: empty home, tools search with no hits, a tool with no document, empty
  spaces, the organiser with no document, settings, the console, and back out of each.
- Arabic: the home screen is Arabic, no English labels are left on it, tool names are Arabic, the
  page counter reads "صفحة 1 من 5", and a tool dialog opens in Arabic.
- Six awkward documents: a text PDF, a scanned image with no text layer, 220 pages, an encrypted
  file, a truncated file, and Arabic right-to-left. Every tool that should run on the scanned page
  ran; the truncated file shows a message instead of opening; the encrypted file is not drawn
  without the password and is readable with it.
- 34 of 34 tools pass on both Android versions, with the per-tool evidence listed above.

## What this does not prove

Said plainly, because a green run that hides these would be a false promise.

- **A PDF with an embedded font that is not installed on the device** was not produced. The fixture
  uses a standard non-embedded font, which exercises font substitution but is not the same thing.
- **A real Arabic text-layer PDF** was not produced: the engine cannot write Arabic text, so the
  Arabic document is Arabic laid out right to left and drawn as an image. Arabic is proven for
  display and layout, not for text extraction.
- **A true process kill** was not performed. The test recreates the activity, which is what rotation
  does, and the saved-state mechanism is the same one a process kill uses, but the kill itself is
  not in the run.
- **A page that fails to render mid-document** and the loading state of a slow page were not driven
  by a test. The retry path exists and is covered by reading the code, not by a failure injected
  into a document.
- **His own phone.** These are emulator runs on Android 11 and Android 14. His Infinix X659B
  outranks them.

## Test harness problems found and fixed on the way

These were failures in the tests, not the app, and each one had been hiding a verdict:

- The audit read the app's state from the wrong thread, which Compose flags as a data race.
- The audit's document fixtures were broken (a PNG written to the PDF path), and the language one
  test chose leaked into the next.
- The audit judged "encrypted file did not open" by the screen instead of by the page not being
  drawn, and expected a dialog from two tools that open the page instead.
- The audit workflow failed even when every test passed, because it looked for report files the
  emulator image refuses to hand over. It now reads the reports the test prints into the device log
  and fails only on a real failure or a missing report.
- The walk expected unlocking to produce a new revision of the open document; it now checks the
  unlocked copy that opens, which is a stronger check.
- The walk counted exported images and opened the newest one while the background writer was still
  finishing it.
- A semantics read that races the app's own drawing threw from inside Compose and failed the case.
  It now counts as "not yet" and the timeout still decides.

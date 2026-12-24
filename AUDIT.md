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

Every control below is exercised on the emulator (Compose instrumentation, real taps) or by the
engine self-check it drives. "How checked" names the test that fails the build if the control
stops working.

### Home

| Control | Expected result | How checked |
| Open file | system picker opens, the chosen PDF loads in the studio | UiSmokeTest + on-device walkthrough |
| Browse all 34 PDF tools | tool directory opens with its search field | UiSmokeTest `homeShowsAndAllToolsOpens` |
| Six suggested tool tiles | each opens its own dialog, close returns home | UiSmokeTest `suggestedToolOpensItsDialog` |
| Recent document row | thumbnail, name, page and time; opens at the saved page, offset and zoom | RecentTest `theExactPlaceSurvivesAnAppRestart` |
| Recent row remove button | drops the entry from the list and from storage | RecentTest `anEntryCanBeRemoved` |
| Recent row of a missing file | stays in the list marked missing, offers to point at the file again | RecentTest `aMovedFileStaysInTheListAndCanBePointedAtAgain` |
| Recent row, most recent | carries the most-recent mark | on-device walkthrough |
| Settings icon | settings screen opens | UiSmokeTest `settingsOpenAndLanguageListShows` |
| Tool that needs a document, none open | explains it and offers the picker, no dead end | UiSmokeTest `openingAToolWithNoDocumentExplainsItself` |

### Tool directory

| Control | Expected result | How checked |
| Search field | filters the 34 tools by name; no match shows an empty-state line | on-device walkthrough |
| Six category chips | filter to that category, "all" restores | on-device walkthrough |
| 34 tool tiles | each opens the matching dialog | on-device walkthrough of all 34 |
| Tile whose tool needs a document, none open | offers to open a file or continue a recent one, then carries on into the tool | UiSmokeTest `openingAToolWithNoDocumentOffersToOpenOne` |
| Active-document banner | names the open document and the page it is on | ToolsEntryTest `theToolbarOpensTheToolListScopedToTheOpenDocument` |

### Studio (viewer and editor)

| Control | Expected result | How checked |
| Back arrow | returns to the previous screen, not out of the app | PagingTest + on-device walkthrough |
| Undo / redo | enabled only when there is history; reverts the last edit | on-device walkthrough |
| Save a copy | writes a new file, confirms with a snackbar | on-device walkthrough |
| Share | system share sheet with the current file | on-device walkthrough |
| Previous page arrow | page − 1, disabled on page 1 | PagingTest `arrowsMoveThroughAHundredPagesAndTheCounterAgrees` |
| Next page arrow | page + 1, disabled on the last page | PagingTest `arrowsMoveThroughAHundredPagesAndTheCounterAgrees` |
| Page counter | opens the jump dialog | PagingTest `arrowsMoveThroughAHundredPagesAndTheCounterAgrees` (taps the counter, then the jump dialog) |
| Jump dialog field + Apply | jumps to the typed page, clamps out-of-range input to the last page | PagingTest `jumpToPageWorksAndBoundsAreRespected` |
| Swipe left / right in view mode | next / previous page | PagingTest `swipingChangesThePage` |
| Zoom out / in | steps the level down / up, shows the current percentage | ZoomTest `zoomButtonsChangeTheLevelAndShowIt` |
| Zoom level label | shows the live level, opens the fit width / fit page menu | ZoomTest `zoomButtonsChangeTheLevelAndShowIt` |
| Pinch on the page | zooms between 100% and 800% around the fingers | ZoomTest `pinchZoomsThePage` |
| Double tap on the page | zooms to 250%, a second double tap returns to fit width | ZoomTest `doubleTapZoomsInAndBackToFit` |
| Drag while zoomed | pans the page both ways, clamped to the page edges; never turns the page | ZoomTest `doubleTapZoomsInAndBackToFit` (pan path), on-device walkthrough |
| Layout toggle (top bar) | switches between one page at a time and continuous scrolling, remembered, keeps the page | ZoomTest `theLayoutToggleSwitchesBetweenOnePageAndContinuousAndKeepsThePlace` |
| Continuous list | scrolls vertically through every page, counter follows the page in view | ZoomTest `scrollingTheListMovesThePageCounter` |
| Go to page (top bar) | opens the jump dialog on every document screen | ZoomTest `theLayoutToggleSwitchesBetweenOnePageAndContinuousAndKeepsThePlace` |
| Organize button | opens the page organiser for this document | on-device walkthrough |
| Tools button (top bar) | opens the tool list for the open document in one tap, not behind an overflow | ToolsEntryTest |
| Overflow (top bar) | reading layout, save a copy, share | ZoomTest `theLayoutToggleSwitchesBetweenOnePageAndContinuousAndKeepsThePlace` |
| Mode chips (view / text / region / draw / note) | change pointer behaviour | on-device walkthrough |
| Tap in text mode | in-place text editor for the tapped line | on-device walkthrough |
| Drag in region mode | area marked, then highlight / redact / stamp / image / sign | on-device walkthrough |
| Drag in draw mode | commits an ink stroke | engine self-check `ink` |
| Tap in note mode | comment dialog commits a sticky note | engine self-check `sticky_note` |

### Page organiser

| Control | Expected result | How checked |
| Page grid | every page shows its number and its real position in the counter | OrganizeTest + on-device walkthrough |
| Tap a page | opens that page in the viewer | ZoomTest `tappingAPageInTheOrganiserOpensThatPageInTheViewer` |
| Long press or corner check box | selects that page for an action | on-device walkthrough |
| Counter in the top bar | shows the current page over the page count, plus the selection size | on-device walkthrough |
| Rotate left / right | only the selected pages rotate, document reopens | OrganizeTest `rotatingSelectedPagesChangesOnlyThosePages` |
| Delete (with confirm) | removes exactly the selected pages, refuses to empty the document | OrganizeTest `deletingPagesRemovesExactlyThemAndKeepsTheRestInOrder` |
| Duplicate | adds one copy of each selected page in place | OrganizeTest `duplicatingAPageAddsOneAndKeepsTheOrder` |
| Insert blank | adds one blank page after the selection | OrganizeTest `insertingABlankPageIncrementsTheCount` |
| Extract | writes a new file with the selection, original untouched | OrganizeTest `extractingASelectionWritesOnlyThosePagesAndLeavesTheOriginalAlone` |
| Drag to reorder | new order is saved to the document | OrganizeTest `reorderingSavesTheNewOrder` |
| Select all / clear | selection becomes every page / empty | on-device walkthrough |
| Action with nothing selected | says to select pages first, does not act | on-device walkthrough |

### Tool dialogs (34)

| Control | Expected result | How checked |
| Each dialog's Apply | runs that operation, writes a new file, opens or reports it | engine self-check, all 38 steps |
| Input fields and sliders | constrain to valid ranges; Apply disabled while required input is empty | on-device walkthrough |
| File / image pickers inside dialogs | return a usable path, cancel leaves the dialog intact | on-device walkthrough |
| Spaces | add files, search, result row opens the hit at its page | engine self-check `search` |

### Settings

| Control | Expected result | How checked |
| Theme (dark / light / system) | applies immediately and persists | on-device walkthrough |
| Language list (11) | applies immediately, RTL for Arabic, persists | UiSmokeTest + on-device walkthrough |
| Invert page colours | affects the viewer only | on-device walkthrough |
| Engine self-check | runs all steps on the device, reports passed/total | UiSmokeTest + CI evidence |
| Check for updates | three honest states: up to date, update with download, check failed | UpdaterTest `evaluate` cases |
| Download button on an available update | opens the APK URL, never an empty link | UpdaterTest |
| Version row | shows the installed version, matching the release tag | on-device walkthrough |

### CLI console and MCP

| Control | Expected result | How checked |
| Run (console) | executes the typed command, prints output or an error line | CliAndMcpTest |
| 30 console commands | each returns output, never a silent failure | CliAndMcpTest |
| MCP switch | starts / stops the server; off by default | CliAndMcpTest |
| MCP port and token | shown, token regenerates, clients listed | CliAndMcpTest |
| 22 MCP tools | each answers over HTTP on the local network | CliAndMcpTest |

## Controls that were broken, and what was wrong

| Control | What it did | Cause | Fixed in |
| Next / previous page arrows | nothing at all | the arrows only changed a state value the renderer never re-read | v24 |
| Page counter | nothing | it was a plain label with no click handler | v24 |
| Swipe in the viewer | nothing | no gesture handler was attached to the page area | v24 |
| Rotate / delete / duplicate / insert / extract on the organiser | selection was lost on every tap, so every action ran on an empty selection | page state was rebuilt from the document on each recomposition | v24 |
| Check for updates | reported "new version 21" on an already-newer build | it compared version strings instead of version codes, and treated a failed request as an update | v23 |
| Search, bookmarks, forms | would have thrown on open | the bridge read a JSON array as an object | v9 |

## Verification log

| Build | Engine self-check | Interface walkthrough | Notes |
| v9 (run 51413504578) | 38/39 steps passed | failed on a test-selector mistake | The device run caught a real bug: search, bookmarks and forms returned a JSON array that the Kotlin bridge read as an object, so those three tools would have thrown. Fixed in the bridge (`rawArray`). The two UI failures were the test looking for text that is only a content description, and a missing wait for idle; both fixed. |
| v10 (run 51418917429) | all engine steps passed | 2 of 5 UI checks failed | Both UI failures were test-side: a lazy grid had not composed the tiles the test looked for, and a text selector matched the search field as well as the tile. |
| v15 (run 51436039337) | 38/38 steps passed on the device | 5 of 5 passed | Green. Every engine operation and every interface check passed on the emulator; APK published as v15. |
| v23 (run 51523619771) | 38/38 steps passed on the device | 5 of 5 passed | Green. Update check fixed to compare version codes. |

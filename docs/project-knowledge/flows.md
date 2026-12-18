# Stable flows and risk points

## Application data flow

1. A platform application assembles database, network, WebView, decoder, inference, and shared app dependencies.
2. Shared application/UI code requests behavior through domain repositories and state holders.
3. Domain code calls the Komga API, offline contracts, transaction boundary, decoder, or inference API.
4. Infrastructure implementations persist or execute the platform-specific work.
5. Presentation state renders loading, data, empty, offline, and error outcomes.

Risk points: duplicate state owners, platform-specific behavior leaking into common code, failed requests represented as empty data, and persistence changes without migration tests.

## Home reading overview

1. Query the selected book API for unfinished and completed books ordered by their real read date. The query runs even when the user has no configured Home groups.
2. Merge local-folder books through the existing offline API, restricted to those libraries and the current catalog identity. Deduplicate book IDs before applying the 20-book limit. A failed request remains an error.
3. Show recent reading first in All, with an unfinished book available for continuation. Unknown page counts use the existing status label rather than a fabricated percentage. Exact default reading groups are represented by the overview; custom groups remain selectable and persist unchanged.
4. Re-entering Home requests fresh data without requiring an SSE event. Reuse the existing reader entry and progress protocol.

Risk points: treating file-modification dates as reading dates, mixing another account's cache, depending on configured groups for history, stale progress after returning, and hiding custom filtered groups.

## Reader mode hints

Image/PDF mode hints compare the initialized reader type and direction with the last displayed signature in the device's image-reader settings. The signature uses stable enum names, without book, account, session or locale identifiers. Leaving a reader resets only its transient request token. The settings wrapper atomically claims a changed signature; unchanged configurations and disabled hints do not display another notification. Re-enabling clears the persisted signature so the next entry or configuration change can show one hint.

V20 adds `readerModeHintsEnabled` and `lastReaderModeHintSignature`, with enabled/empty defaults for existing data and old browser JSON. Accepted preference writes finish when the settings screen closes; failed writes leave the saved value visible and report an error. Other application notifications and reading-preference saves are outside the hint filter.

## Optional series metadata

1. Load the base Komga series or collection page through the existing authenticated API.
2. When both Komf integration and MangaBaka are enabled, fetch linked metadata within a three-second budget.
3. Preserve series identity, ordering, pagination and reading counts while attaching optional metadata. A failed enrichment retains the base result and produces a localized notice; a failed Komga request still fails normally.
4. Load MangaBaka tag suggestions separately from the detail page's loading state. Local-library routes do not request those suggestions.
5. On cancellation, propagate cancellation instead of publishing a successful fallback. Repeated enrichment failures emit one notice until that loader observes a successful response.

Risk points: optional service failures replacing useful catalog content, local IDs reaching Komf, changed pagination, and saved series JSON lacking the new optional field.

## Remote and LAN selection

Each `MainScreen` owns a serializable navigation identity. A new login gets a new identity; Activity recreation retains the current one. `SessionNavigators` retains destination navigators while a reader hides their composition and disposes their screen models when the owning main-screen session ends. Immersive screens are disposed when removed from the tab navigator, while screens still in its stack survive overlays. Each reader opening has a distinct serializable session key, so an immediate reopen cannot reuse the previous reader model. Unconditionally disposing nested navigators on composition removal would also destroy the reader's return stack.

`MainScreenViewModel` applies early deletion events after the active navigator is available. A series-deletion event leaves the current series or one-shot screen only when its ID matches the deleted series.

The library series list cancels an older filter request when the filter changes and applies only the latest request for the current filter. A late response or failure from an older refresh cannot replace newer search results or display an obsolete error.

1. Load the primary remote URL and optional LAN URL from settings.
2. When automatic switching is enabled, probe the LAN endpoint without replacing the primary configuration.
3. Use LAN while reachable; otherwise use the primary remote endpoint.
4. Re-evaluate when Android connectivity changes and when the relevant app lifecycle restarts.
5. Preserve authentication and expose failures without logging secrets or private addresses.

Risk points: probe races, stale active URL, destructive settings rewrites, and treating authentication failure as network unavailability.

`ServerUrlResolver.resolution` distinguishes pending selection, a resolved route, and an unconfigured server. A configured initial address is not proof of readiness. Each selection has a generation; cancelled probes cannot publish over a newer configuration. `isCurrent` also checks the settings inputs before their collector runs. When LAN selection is unavailable or disabled and the settings are unchanged, repeated network notifications retain the primary route's generation so they cannot cancel an in-flight login.

`LoginViewModel` owns one login task with a 15-second total deadline, including preparation and route selection. `OnlineLoginCoordinator` gives automatic network attempts six seconds each, with at most two attempts and a 300-millisecond retry delay. Connection failures, timeouts, and HTTP 502/503/504 can retry. Credentials are submitted once. Only a complete session from the current task and route can update authentication. Offline login bypasses route selection. The existing background authentication reload keeps its separate three-second policy.

Login and LAN settings validate addresses with the connection URL parser before saving them. Network Settings keeps a draft address until Apply. The resolver receives saved configuration changes through its settings flows. Check connection refreshes an unchanged address. If an older stored address cannot be parsed, credential initialization has no active URL and the login form remains available for correction; it must not select another server's API key or persist an authentication cookie against a fallback address.

## Offline download and reading

1. A user requests a download for a supported book/media type.
2. Offline domain state records intent and progress while platform storage writes the file.
3. Completion links the cache record and local file for browsing and reading.
4. Offline mode resolves supported content locally and records useful redacted information/errors.
5. Deletion removes both record and owned file safely; restart reconciles partial or stale state.

Risk points: partial files, cancellation, record/file divergence, missing error details, deleting paths not owned by Komelia, and format-specific reader differences.

## Local folder libraries

1. A native app can prepare a local-only root user and media server, allowing startup without Komga credentials.
2. The user grants a folder; Android persists the Storage Access Framework tree permission and desktop keeps the selected platform path.
3. `LocalLibraryManager` recursively lists supported files, creates stable library/series/book identities from relative paths, and stores metadata in the existing offline database.
4. Unchanged size and modified-time pairs are skipped unless a local EPUB has an older inspection version. EPUB inspection imports EPUB 3 navigation or EPUB 2 NCX, falls back to the spine when no TOC exists, and persists a byte-weighted position index. Reinspection keeps book IDs, metadata locks and reading progress; missing records are removed without deleting source files.
5. Image/PDF pages and EPUB resources are served through the existing offline reader APIs. Local EPUB manifest links are resolved to the internal book-resource route before reaching either EPUB reader.
6. Startup scanning and Android WorkManager discover later changes according to the stored scan interval.

The Local screen reloads its current page when revisited, so reading progress reflects changes made in a reader without starting a folder scan. Search and filter changes start a new load without waiting for an obsolete database read; only the latest matching result updates the list.

Risk points: revoked folder permissions, unstable IDs after moving files, archive path encoding, relative EPUB resources, duplicate scans, PDF rendering and accidentally treating local source files as app-owned cache.

Android and desktop comic import and reading share `ComicArchiveService` through the JVM shared source set. Filename extensions discover candidates, including 7z and CB7; signatures select ZIP, RAR or 7z. A renamed archive retains its real media type and source identity. EPUB remains ZIP-only and keeps its publication validation. Android renders PDF pages with `PdfRenderer`; desktop uses `DesktopPdfExtractor`, with Core Graphics on macOS and PDFBox on Windows/Linux. Rendered dimensions are bounded to 4096 pixels.

`AndroidArchiveSourceAccess` provides direct seekable access or a bounded temporary copy for non-seekable providers. EPUB's `AndroidZipArchiveOpener` uses the same access layer. `ArchiveScratchSpace` counts provider copies and 7z caches together: 1 GiB per file, 2 GiB total, with 128 MiB of storage reserved. Permission and parser failures do not trigger alternative parsers.

`SevenZipCacheConverter` sequentially validates and converts 7z to a private, uncompressed ZIP. It limits each decoded entry to 64 MiB, the total to 1 GiB, entries to 10,000, and decoder memory to 128 MiB. A process-wide lock permits one conversion at a time. It rejects unsafe or duplicate paths, encrypted entries and unsupported methods. A checked `.part` file becomes a cache only through atomic rename. Original archives are never modified or extracted into user folders.

The service keeps at most two archives across live handles and inactive disk caches. Cache keys include source identity, size, modification time and a format version. Missing modification times add a process-session key. Source changes, failure, cancellation and eviction retire owned resources. Completed caches survive restart; startup removes only owned temporary or obsolete cache files. Capacity failures can reclaim idle caches and retry the same operation once. The local-folder and reader UIs share localized failure messages and observe transient preparation state. Manual scans have an explicit Cancel action; scan failures preserve existing book records and progress.

Local chapter labels and `metadata.numberSort` preserve decimal values such as `1.5`. The integer book position stays separate. Rescanning unchanged books repairs unlocked metadata without reopening archives or changing book identity and progress.

## Reader navigation

### HarmonyOS local-content route

1. Login offers local-only mode without a Komga account. The selected destination is restored from Preferences without changing existing enum values or deleting saved server credentials.
2. The picker grants a directory where supported. Devices without durable folder grants import selected files into app-owned storage instead.
3. `LocalLibraryIndexer` completes the listing before replacing the index. Permission/listing failures retain the previous index; removal/exclusion deletes progress before book rows inside one transaction.
4. `AvailableContentRepository` exposes local books and the current account's completed downloads to Local, Home, and unified search. Search requests use the same modified-date order as their merge comparator and report partial coverage.
5. Local reader routes use native image/PDF/EPUB adapters and `LOCAL_PROGRESS`, never Komga progress or the server outbox. Index revisions invalidate retained local reader images on reopening.
6. Startup, return-to-foreground, and a foreground timer scan according to preferences. This is not an OS background job and does not promise scans while the process is stopped.

Download task cancellation retains the record and reusable files. Explicit task removal distinguishes retaining files from deleting both completed and partial downloads. Additive schema v10 stores task titles, byte progress, and speed; guarded writes cannot restart paused/cancelled tasks.

### HarmonyOS reading and annotations

`ReaderDisplay` applies window preferences during reading and restores brightness and screen wake state on hide. `ReaderSession` owns jump history and text ranges. `ReaderNotebook` uses `ReaderNotes` with Harmony database v11, keyed by namespace, book ID and creation time. Notes stay separate from progress and the upload outbox. Color correction falls back to the device setting only for a missing per-book row. The empty namespace and book pair stores that default.

See [HarmonyOS Android parity](../../komelia-app/harmonyApp/android-parity.md) for the native implementation, known differences and device checks.

### Shared reader route

Image Reader settings can store a global color-correction snapshot copied from a saved curves or levels preset. The initial default is disabled. Selecting a preset copies its values; later preset edits or deletion do not change the snapshot. This applies through the existing image processing pipeline, not EPUB text styling.

Books have three policies: inherit the global default, use custom book values, or disable correction for that book. SQLite V17 marks existing book corrections as custom and adds a nullable global setting. Missing IndexedDB policy fields also mean custom for existing records; missing records inherit. Switching policy preserves custom curve and level values. Saving custom values and their activation is one transaction. Returning to inherit restores live global updates. Identity-valued custom settings remain an override rather than silently re-enabling the global default.

Global changes invalidate the active correction lookup table and notify the image pipeline to reload affected frames. A grayscale image skips RGB mapping and retains ownership of the value-mapped image returned to the caller. Reading progress, Komga API contracts and original image files are unchanged.

Each color-editor entry owns a new serializable screen identity. Closing saves before popping and disposes the editor model explicitly, so another book or a reopened editor cannot reuse stale policy or preview state. Disposal cancels preview work before releasing its original native image.

Image readers reload the current book through the selected content API at entry. A book passed by navigation is a display snapshot and cannot supply the authoritative saved progress. TTU continuous mode keeps scrolling on the document used by its bookmark calculator and window scroll listeners; horizontal clipping must not introduce a second scroll container on `#app`. Its character-position lookup allows one CSS pixel of scroll-rounding tolerance so reopening at a paragraph boundary does not repeatedly move the bookmark backward.

Android image readers expose current-page sharing through the optional domain `PageShareService`. The action captures the current book and one-based page before fetching original encoded bytes through the selected content API. It does not export the rendered viewport, crop, color correction or a double-page spread. Other platforms omit the action. Android validates the image header, stores one temporary image in the dedicated cache directory, and grants read-only access to that file through `PageShareFileProvider`. Failed launches remove their temporary file; completed launches retain it for receivers, with owned files older than 24 hours cleaned on later shares. Opening the system chooser does not send the image.

Book details also refresh through the selected content API on every entry. A retained detail model cannot depend on receiving a progress event while the reader is open; its event listeners remain single-instance across entries.

PANELS mode separates page-load lifetime from the current page's presentation job. `RetainedPageCache` keeps in-flight neighboring loads when they become visible. Leaving the reader cancels both scopes and releases cached images, including images allocated before a cancelled decode or detection finishes.

`PanelsReaderState` forecasts upcoming panels in the configured reading order, including the existing whole-page step before a page turn. The PANELS-only `panelPrerenderCount` setting accepts 0 through 2 and defaults to 1. Zero disables neighboring loads and speculative pixels. SQLite migration V16 preserves existing settings with that default; browser JSON uses the same default for missing fields.

`ReaderImage.prefetch` prepares static-image pixels without changing the visible painter or reading progress. `TilingReaderImage` matches prepared frames by source generation, raster size, and tile geometry. All speculative frames share a 32 MiB pixel budget per panel reader. Over-budget views are skipped. This limit excludes decoded originals, inference memory, visible frames, and retired frames still held by a painter. Foreground requests interrupt speculative work after the current native operation. Crop, sampling changes, eviction, and shutdown invalidate prepared pixels.

Online Komga sibling navigation uses the remote chapter directory even when the current book has cached content. Local-source books and explicit offline mode use the offline directory. Online read lists keep their own order; the existing offline series fallback remains unchanged. A sibling lookup or page-list failure is a retryable state, not the end of a series. Retrying updates neighbouring books without resetting the current book, page, or zoom.

1. Detail or library navigation opens an image, PDF, or EPUB reader with a stable content/progress identity.
2. The reader distinguishes tap zones, drag/swipe gestures, controls, and system navigation.
3. Progress updates through the existing protocol without a gesture triggering multiple page or stack changes.
4. Back first closes the top reader overlay, then exits the reader once, then follows the application stack.

Paged image loads belong to an explicit window of up to five spreads and ten pages. Changing the visible spread cancels its presentation wait, while image loading and crop processing remain reusable inside that window. Eviction or reader shutdown closes the owned load; a stopped window cannot accept late loads. Android published tile bitmaps remain owned by any outgoing painters/render frames until those references are released, rather than being manually recycled on replacement.

Native decode, crop replacement, and resize operations share an image mutex across suspensions. Coroutine cancellation requests shutdown, but native images and source handles are released only after processing jobs complete. A single-parallelism dispatcher is not a substitute for that ownership boundary.

Static tiled pages publish a bounded whole-page preview before waiting for high-resolution tiles. The preview's longest edge is at most 768 pixels, it is reused across zoom and viewport changes, and crop/source replacement creates a new preview. Frame publication owns both preview and tile pixels; page shutdown releases that ownership through the platform retirement policy. Preview pixels fill only gaps in the loaded tile geometry so translucent content is not composited twice. Small full-frame images and animated images do not create this additional preview.

Continuous readers observe the first visible item index and offset, viewport bounds, and visible-item geometry before requesting visible image regions. Observing only the offset loses page changes with equal offsets and remeasurement without scrolling. The existing conflated, delayed update path remains in place; unchanged geometry does not retrigger it.

Tiled images keep the latest visible request and its serial in one atomic state, which also acts as the renderer's conflated queue. Foreground scrolling and background next-page loading must not write a separate queue that can diverge from that state. Reloads version the current viewport without restoring an older rendered position.

Risk points: duplicate Back handlers, click-through overlays, drag-end taps, stale progress, system-edge conflicts, and unsafe-area overlap.

Local EPUB positions describe approximate reading progress, not physical pages. Komga reads the cached positions service without scanning the publication before first paint; local progress matching accepts internal absolute resource URLs and archive-relative locators. Chapter scroll handoff is armed only by a single-finger vertical gesture and may finish after momentum settles. Touches originate inside the iframe, but the SDK scrolls the outer `main#iframe-wrapper`; use screen coordinates for gesture distance and the wrapper for scroll events and boundaries. It is disarmed after one navigation, cancellation, expiry or resource replacement, so initial short chapters cannot auto-skip.

When that wrapper has reached a boundary, the gesture calls `nextResource` or `previousResource` directly. SDK `atEnd` and `atStart` are fallbacks only when the wrapper is unavailable. Tap and keyboard page navigation keep their existing page-first behavior.

Both EPUB readers consume native Back to dismiss an open footnote before exiting. Footnote previews display the publication’s text without moving the reading position. TTU resolves links in the combined reading order before pagination. The Komga reader resolves references against the active book’s resource URL inside its iframe. TTU projects ruby into separate base-text and phonetic search strings and maps matches back to the existing reading coordinates.

The EPUB host observes engine state after the WebView is mounted. TTU resolves its document or completes the load with an error. Komga events carry the WebView session's load generation, and the host times out a load that does not report readiness within 30 seconds. Retry creates a new WebView session for the current target. Incognito completion closes the reader without changing progress.

The Komga EPUB reader's `BookSiblingState` owns previous and next lookups by current book and generation. Switching books immediately invalidates both directions. A failed lookup stays distinct from an empty boundary. Clicking the failed direction retries only that request and preserves the current reader and progress until navigation succeeds. Loading clicks, stale completions, self-references, and disposed requests cannot navigate.

`KomgaEpubReaderState` gives each native document a fresh `EpubReaderSession`. Close and model disposal retire its bridge callbacks and navigate the document to `about:blank`; Android's WebView wrapper `close()` alone does not stop JavaScript. A retained screen creates a new session when its native view is recreated, even before its initialize effect runs. Book results check the session before changing native book identity. Queued final progress writes remain allowed. The JavaScript reader also clears navigation on `pagehide` and explicit close.

Book details load chapters from the existing WebPub manifest. A selected href is a one-shot `EpubScreen` input consumed by the chosen reader. Komga receives an initial locator with the original fragment; TTU receives a transient initial chapter href. Its continuous reader uses chapter/anchor navigation for that request; ordinary bookmark restoration retains the existing character-count rules. An explicit entry remains anchored through initial wrapper measurement, then releases that anchor when reading moves away. The requested href belongs to that reader instance; explicit entries replace a retained implementation while ordinary re-entry keeps it. Selection does not itself persist progress. Normal reader progress writes retain their existing ownership. Detail expansion and chapter navigation are separate controls.

TTU passes the manifest's nested table of contents to its navigation drawer separately from the reading-order sections used for progress. It maps each usable link to the corresponding reading resource while retaining its fragment; a missing usable table falls back to the reading-order chapters. The drawer estimates the current fragment from the rendered reading position and expands its ancestors without changing stored progress. In paginated mode a fragment jump waits for the target section to render before locating the anchor. A newer jump cancels the pending one.

TTU reveals its desktop edge page controls on pointer hover or keyboard focus. Touch devices use the reader toolbar for those actions, leaving publication text unobstructed while the toolbar is hidden. System Back and the desktop title-bar exit ask TTU to save before closing. Bookmark writes stay ordered, and a failed save keeps the reader open with retry and explicit exit options. Manual bookmarks retain their existing behavior. Incognito reading does not persist progress, and normal and incognito sessions use separate screen models.

Series details hide global phone navigation and retain one reading action. On macOS, the volume list and book detail use separate pages. Other wide layouts keep the list and a nested book detail together. Reading opens on the surrounding `AppTab` navigator so the reader fills the application while retaining the selected series and list state. A cached copy remains available when its remote file disappears; resume lookup skips missing remote-only volumes.

## Android LAN permission and Web API keys

Android 17 uses `ACCESS_LOCAL_NETWORK` for LAN connections. Native login and retry actions request permission through the system dialog. Automatic login failures offer the permission flow once per login screen. Dismissing or denying permission does not disable remote-server login or local-library access. Android variants retain `ACCESS_NETWORK_STATE` for the fork's route selection.

Web Komf login accepts an API key through `ApiKeyStore` and the existing bounded login coordinator. Keys are selected by the current server URL in memory and stored by server URL in browser storage. Changing server must never attach the previous server's key. Logout removes the selected server's key. Android and desktop retain cookie login.

## Server announcements and application updates

Server settings announcements use only the active Komga session's `KomgaAnnouncementsApi`. A failed server request is an error, not an empty feed or a fallback to GitHub release notes. Application version checks and Komelia release notes remain under App settings / App updates. Keep the existing server-admin navigation gate and read-status API unchanged.

Android releases retain exactly one `.apk` asset in the existing GitHub Release so older in-app updaters always receive the universal package. An optional `android-abi-apks.json` points to separately hosted, versioned ABI APKs and their SHA-256 values. When in-app installation is enabled, the updater selects the first valid device-supported ABI and checks its downloaded hash before committing the installer session. A missing, invalid or unavailable manifest falls back to the universal APK, as does an ABI download or checksum failure. Debug builds continue to open the release page instead of replacing the separately identified release app.

## Localization

Poster grids share `posterGridCells`, including loading placeholders and the settings preview. Compact and medium mobile layouts use the existing card-width preference as density: the default 240 gives three columns, bounded by actual width and touch-target size. Larger mobile layouts, desktop, and Web retain adaptive minimum widths. No additional preference or migration is needed.

Settings updates serialize the read-transform-save-publish sequence. Card-size drag events coalesce to the latest value and finish an in-flight save when leaving the settings screen. An earlier database write must not overwrite the final slider position or another preference.

1. Persist `SYSTEM`, `EN`, or `ZH_CN` using the stable setting values.
2. Apply locale before the root resource environment is composed; Wasm may reload after persistence.
3. Resolve first-party Compose and EPUB control strings in the selected language.
4. Verify layout with long English and Chinese strings and with missing/empty metadata.

Risk points: raw enum/API values shown to users, duplicated string systems, stale resources, and dynamic lists that bypass localization.

## Pull request to Release

1. Implement and verify a task in an isolated branch/worktree.
2. Open a pull request with user-visible outcome, issue reference, SemVer impact, and actual evidence.
3. Review and merge only after acceptance criteria and required checks pass.
4. Select the highest required SemVer level and update every version source.
5. Create a draft Release with concise Chinese and English modules.
6. Build, upload, inspect, install, or launch only the packages in scope.
7. Publish after tag, version, title, notes, and assets agree.
8. Reply in each reporter's language and close fixed issues only after the relevant published assets are verified.

Risk points: merged code described as released, stale About version, wrong repository changelog, mutable tags, untranslated notes, and asset presence mistaken for runtime verification.

## Appearance and retained reading sessions

1. Restore material and transparency preferences with classic defaults for legacy data. Keep theme enum values and publication settings unchanged.
2. Persist appearance choices through the existing settings repository. On save failure, show the last saved choice and a retry action; a newer queued choice takes precedence over an obsolete failure.
3. Compose chrome in a sibling layer to its sampled content. Disable capture for solid fallback and hidden reader controls. During scrolling, share a pause budget across nested scopes and wait 250ms after the last scroll before restoring capture.
4. Select the retained EPUB implementation by reader type on each entry. Reuse the same type; dispose the previous implementation when replacing it. Changing chrome must not key/reload the publication view.
5. Query the optional chrome bridge when EPUB controls open. Older hosts and a hung/missing bridge retain classic chrome; publication CSS and positions are outside this contract.

Risk points: persisted enum changes, sampling an ancestor containing the same effect, empty toolbar subcomposition, capture-layer churn between consecutive gestures, Web popup accessibility regressions, and confusing emulator frame statistics with physical-device acceptance. See [the appearance verification report](../verification/liquid-glass-20261022.md).

First-party dialogs, menus, sheets and tooltips use the same `HazeInput.Sources` material as their owning content. Native dialog and popup primitives retain focus and dismissal ownership. Do not replace source input with a current-window backdrop for cross-window overlays. The pinned Haze [dialog contract](https://chrisbanes.github.io/haze/2.0.1/core-concepts/#dialogs) describes this boundary. Keep reduced transparency, source lifetime and scrolling budgets intact.

### HarmonyOS reader entry and page progress

All catalog, local and download entry points use `openReaderPage` before importing the EPUB page. A missing Reader Kit can terminate the process during module loading, before a page-level exception handler can run. The existing EPUB page can retry its own route after loading.

Local thumbnails and pages share `LocalArchiveReader`. Raw Deflate counters come from the native `getZStream()` result. Validate compressed and decoded lengths, directory boundaries and CRC before handing the bytes to Image Kit. A failed image is evicted after its last consumer releases it. `ReaderProgressGate` waits for successful image decoding of every target page in the current spread. Preloading or completing a superseded target cannot advance progress by itself.

### HarmonyOS selection, metadata and downloads

The root host owns library selection so Back clears the selection before leaving the library. Series detail handles its own book selection. Batch actions capture the selected IDs when the action starts.

Book, series and oneshot editors use fresh Komga responses. Each editor mounts its controls after hydration and compares its editable values, including locks, against the last loaded or successfully saved snapshot. A failed load leaves retry available. A failed write retains the draft. Oneshot updates still use separate series and book requests.

Download completion and file removal notify the active account through DownloadRuntimeEvents. AppState refreshes the available catalog and home feed, then publishes the revision watched by local browsing and search. Removing only a task keeps its files available.

### HarmonyOS browsing and continuation

Home opens the leading in-progress item through the same guarded reader route as detail pages. The group action expands the current feed, which retains the existing server result limit. Series and book searches keep separate paging and source coverage. The combined tab adds their category counts. The availability filter skips remote requests and keeps device imports and the active account's completed downloads.

Library and collection series share a view preference during the app session. Online book details request the previous and next book independently. Missing neighbors do not block reading. Local and offline adjacency stays within the available library and series. Moving to another volume replaces the detail route. Read-list drag and arrow controls update the same draft order and retain the existing explicit save and conflict check.

### HarmonyOS settings and reading

Settings groups link to reader preferences, local folders, offline storage, accounts and management. Appearance changes update the window policy and the native navigation surface. Compact glass detail pages use Back to return to browsing. Offline storage separates downloaded books from decoded images. Clearing unused memory must retain images held by active readers. Admin changes fetch current roles and change only the administrator flag after confirmation.

ImageReader uses PagePreview for cancellable slider previews. A preview must not advance reading progress. EPUB still requires Reader Kit. Android archive libraries (Commons Compress, XZ and junrar) use the JVM. Recognizing RAR or 7z names on HarmonyOS does not provide decoding. A native decoder would need license review, bounded output and memory, cancellation and safe entry paths before integration.

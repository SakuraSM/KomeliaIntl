# Testing guide

The reusable [regression suite](../../tests/regression/README.md) defines profiles, case IDs, commands, and acceptance records. Start with `node scripts/regression.mjs plan core`. A green command result does not complete pending device cases. Use the detailed routes below to expand the selected profile when a change affects additional consumers.

Select tests from impact, not from habit. A green narrow test does not replace an affected platform build or a runtime scenario.

## Baseline checks

Run for every change:

```shell
node scripts/check-harness.mjs
git diff --check
rg -n '^<<<<<<< |^>>>>>>> |^=======$' --glob '!third_party/**' .
```

Run shared UI tests for every application code change:

```shell
./gradlew :komelia-ui:allTests
```

## Impact matrix

| Changed area | Focused checks | Required consuming checks |
|---|---|---|
| Shared Compose UI, resources, or navigation | Relevant `commonTest`, then `:komelia-ui:allTests` | `./gradlew androidDebug desktopJar komfWebUI` |
| Domain behavior | Affected module `allTests` | UI tests plus all consuming applications |
| Database or settings persistence | Migration/repository tests using previous data | UI tests and affected native/Wasm builds |
| Offline downloads or logs | Offline module tests, restart/error-path scenarios | Android and desktop builds; real cache add/read/remove flow |
| Remote/LAN switching | Selection and connectivity state tests | Android connectivity-change flow and at least one non-Android client |
| EPUB package | Package-local checks | Both package builds, then `./gradlew buildEpubReaders` and an EPUB smoke test |
| Android-only | Targeted Android test | `./gradlew androidDebug`, install, launch, and reported flow |
| HarmonyOS-only ArkTS/UI/RDB | `bash komelia-app/harmonyApp/scripts/harmony-test.sh`, including SQL migration/cleanup fixtures and Hypium logic | HarmonyOS HAP build; separate device upgrade, picker grants, local readers, cancellation/recovery and system-bar checks |
| Desktop-only | Targeted JVM test | `./gradlew desktopJar` and the affected installer task |
| Wasm-only | Targeted Wasm test | `./gradlew komfWebUI` and browser smoke test |
| Native decoder, JNI, WebView, or ONNX | Module tests where available | Platform-native dependency build and consuming package |
| Version or Release policy | `scripts/test-release-policy.sh` | Version and notes checks plus artifact verification |
| Documentation only | Harness check and link review | `git diff --check` |
| Harness checker | `node --test scripts/check-harness.test.mjs` | Harness check and `git diff --check` |

For the EPUB readers, run package commands from their directories:

```shell
cd komelia-epub-reader/ttu-ebook-reader
npm run check
npm run build
```

```shell
cd komelia-epub-reader/komga-webui
npm test
npm run build
```

`komga-webui` has no declared `check` script; its `build` script performs `vue-tsc --noEmit` before Vite.

For local EPUB navigation, run offline `LocalEpubNavigationTest`, `ProgressMarkProgressionActionTest` and SQLite `LocalLibraryManagerIntegrationTest`. Cover EPUB 2/3 nested TOCs, position endpoints, absolute resource URL progress and reindexing an unchanged legacy book without losing locked metadata or saved progress. The package `npm test` covers slow swipes, post-touch momentum, short-chapter non-skipping, pinch/cancel, expiry and cleanup. Repeat the actual touch flow on Android; event-model tests are not device input proof.

For TTU contents and fragment changes, run `TtuNavigationTest` and the TTU `npm run test:browser` suite with Playwright and a Chrome executable available. Exercise nested EPUB 2 and 3 entries in continuous and paginated readers on a device or emulator; include reopening the book and navigation within the same resource.

## UI and interaction matrix

When rendering or interaction changes, cover the relevant subset:

- Widths: 360dp, 412dp, 600dp, 840dp, and 1280px.
- Themes: Light, Dark, and OLED for color, elevation, or system-bar changes.
- Locales: English and Simplified Chinese; include long translated strings.
- Input: touch, mouse, keyboard, Back, and Esc when navigation or overlays change.
- States: loading, empty, error, long content, missing metadata, offline, and slow network.
- Readers: image, PDF, and EPUB for shared reader/navigation changes.
- Accessibility: focus order, semantic labels, contrast, safe areas, reduced motion, 48dp touch and 40dp pointer targets.

Use real Komga content only when authorized. Redact credentials, addresses, filenames, account data, and private book content before committing evidence.

## Android test-package handoff

When the user will validate on a physical device, follow [Android device validation](android-device-validation.md). Deliver an identifiable debug APK that coexists with production, verify its packaged labels and signature, and keep physical-device acceptance pending until the user reports results.

For Android JNI, decoder or ONNX changes, validate the final APK or AAB with `java scripts/CheckAndroidNativeAbis.java <package> komelia-infra/jni/src/androidMain/jniLibs/arm64-v8a komelia-infra/database/sqlite/src/androidMain/jniLibs/arm64-v8a`. The checker compares the library set and ELF architecture for ARM64, ARMv7, x86 and x86_64. Run `node --test scripts/check-android-native-abis.test.mjs` for the checker itself. Install the final APK on the affected architecture and run `AndroidOnnxRuntimeRecoveryTest` for JPEG and PNG decoding, native model-load failures, retry and CPU inference. The Android native validation workflow builds ARMv7, x86 and x86_64 dependencies and runs this package test on x86 (API 30), translated ARMv7 (API 30) and x86_64 (API 35) emulators, checking the selected ABI. `bash scripts/test-zlib-arm-auxv.sh` exercises the zlib ARM platform check with missing and valid platform values using the pinned source and build patch. Static package checks and translated execution do not replace physical-device acceptance.

For an ABI-specific APK, append its expected ABI to `CheckAndroidNativeAbis`; the checker then requires exactly that ABI. For APK distribution or update changes, also run `node --test scripts/stage-android-release.test.mjs`, the `AndroidAbiApksTest` and `AndroidAbiManifestDownloadTest` JVM tests, and `AndroidAbiUpdateTest` on Android. Verify the final universal package contains all four ABIs and each final split contains only its expected complete library set. Check signing, installed ABI, 16 KiB ZIP and ELF alignment, safe fallback to the universal APK, and an upgrade from the preceding release. The signed release and physical-device checks remain pending until run against those artifacts.

For login or application lifecycle changes, run `AndroidWarmRelaunchTest` on a dedicated Android emulator. It finishes and recreates the activity while the process remains alive and checks that the authenticated session reaches the main navigation. The Android validation workflow also runs it on the x86_64 API 35 emulator.

## Evidence record

HarmonyOS SQL fixtures run the production additive schema and cleanup statements on host SQLite. They are not device RDB integration tests. Hypium Previewer results do not establish picker, PDF/Reader Kit, native ZIP inflation, filesystem grants, or physical-device behavior. For a code-alignment-only handoff, leave these runtime scenarios explicitly pending. An unchanged Gradle task reported `UP-TO-DATE` is reuse of existing test outputs, not a fresh execution.

In the pull request or handoff, list each executed command and manual scenario with its result. If a required check is blocked, include the reason and the closest substitute; do not silently omit it. Installed and launched packages are stronger evidence than artifact presence alone.

## Desktop startup

Run the installer smoke scripts in the desktop workflow. Require both a visible window and the
application-initialization log event, then inspect the screenshot. A native-library or keyring
failure can open an error window while the process stays alive.

Linux verification needs WebKitGTK, a desktop-menu directory, and a D-Bus session with a test
keyring. After changing native-library loading, verify initialization with the system WebView
loaded first and exercise the bundled image decoder. Preserve the decoder's bundled GLib path
when the WebView is unavailable. Keep container reproduction separate from the final CI package.
`scripts/verify-linux-installer.sh` prepares the Linux fixture, installs the DEB, runs the native
probes, and delegates GUI capture to `scripts/desktop-smoke-linux.sh`. Its package lookup uses
the system `grep`; the runner does not need ripgrep installed.
`scripts/DesktopNativeSmoke.java` runs against the installed jars, calls the production library
initializer, then decodes and resizes a synthetic PNG and checks every RGBA pixel. Linux runs
both `system-webview` and `bundled` modes in separate processes; Windows runs `bundled` mode.
The same probe constructs a lookup-table operation and checks PNG/JPEG thumbnail decoding.
The lookup-table graph reproduces GLib sorting-symbol failures missed by a single-input resize.
`DesktopWebviewSmoke` runs against the installed jars and loads a synthetic page through the
native request interceptor. It checks navigation, Unicode responses, rejected native calls,
and book-resource loading. Linux runs it under Xvfb and Windows uses its desktop session.
`desktop-compatibility.yml` builds the Linux and Windows native libraries and installers, then
runs these probes without publishing a Release.
The Linux native build checks all GLib symbols required by VIPS and the JNI libraries against
the system compilation baseline before packaging.

On macOS, run `scripts/macos/build-native.sh` before the JVM tests and packaging. Run
`:komelia-infra:webview:jvmTest`, `:komelia-domain:offline:jvmTest`, `desktopJar`, and
`desktopDmg`, then run `scripts/macos/verify-installer.sh <dmg> <evidence-directory>`.
Run `DesktopNativeSmoke`, `DesktopOnnxSmoke` and `DesktopOnnxExitSmoke` against the built desktop JAR.
The installer check also requests a normal application exit and requires status zero. Verify both EPUB readers with images and
stylesheet resources, plus comic and PDF reading and progress. Record Apple Silicon and Intel
results separately. A locally built, ad-hoc-signed DMG is not evidence of notarized distribution.

`LoginContentLayoutTest` measures the real login form at desktop and phone widths. Keep the
maximum width before `fillMaxWidth` so an incoming full-width constraint cannot defeat it.

`ReaderBackShortcutTest` dispatches Alt+Left through the paged, panel, and continuous reader
key handlers. Returning must preserve the current page or scroll position, and plain Left
must still navigate. Repeat the shortcut from a non-first page and reopen the book on desktop.

Windows verification enumerates visible windows owned by the launched application process tree.
`Process.MainWindowHandle` alone can miss a window owned by a child process or another native
window. On failure, retain the scoped process/window inventory and a runner screenshot so a
window-discovery failure can be distinguished from application initialization or rendering errors.

## Image upsampling and local-library cleanup

For global color correction, run core `EffectiveColorCorrectionTest`, SQLite `DefaultColorCorrectionIntegrationTest`, UI JVM `DefaultColorCorrectionContentTest`, `DefaultColorCorrectionStateTest`, `GlobalColorProcessingTest`, and the UI Wasm `ColorCorrectionBrowserStorageTest`. These cover default-off, legacy overrides, inheritance, explicit off, identity overrides, transaction rollback, save cancellation/failure, live lookup-table changes, grayscale ownership, IndexedDB reopen and old browser settings JSON.

Run `COLOR-01` on the final debug APK. Create a preset through the book editor, select it as the global default, compare inherited and custom books, disable correction for one book, return to inheritance, restart and verify settings and reading position. Capture the actual rendered difference, not just the selected label. Repeat the new controls in English and Simplified Chinese. An unavailable device or system image stays pending.

`ColorCorrectionScreenIdentityTest` covers isolation between books and repeated entries, Activity-state serialization and legacy identity restoration. Native acceptance must open A's editor, close it, then open B's editor in the same app session; cold-start-only testing misses retained-model bugs.

Run `:komelia-domain:core:jvmTest` for stable tile prefetch bounds while panning. Run `:komelia-infra:image-decoder:shared:allTests` for kernel weights, alpha handling, tile halos, and pixel formats. Run `:komelia-infra:database:sqlite:allTests` for persisted sampling values and local index cleanup, including rollback and actual external file/folder deletion. On Android, compare Lanczos3, Mitchell, and bilinear using synthetic small images; exercise pinch zoom, panning, mode changes, and restart. Record physical-device and panel-detection checks separately from image-renderer checks.

For reader gesture changes, run the JVM Compose `ScalableContainerGestureTest` and repeat maximum zoom followed by both short and wide pinch-in gestures on Android, including while enlarged tiles are rendering. Touch thresholds must use the same coordinate units as pointer positions.

For HarmonyOS reader changes, run the HarmonyOS suite above. It includes `ReaderSession.test.ets` and host SQL checks for v11 annotation isolation. Repeat the [device scenarios](../../komelia-app/harmonyApp/android-parity.md) with an upgraded store and native EPUB on a physical device.

## Reader image lifetime, preloading, and OLED

`ReaderModeHintEffectTest` covers initialized first-entry hints, composition restoration, changed configurations, delayed preferences, cancelled requests and failed saves. The device-wide mode/direction signature survives new books and reader sessions. `ReaderModeHintSettingsIntegrationTest` covers the V19-to-V20 migration, unchanged historical checksums, database reopening, concurrent claims and save failures; `ReaderModeHintBrowserStorageTest` covers old JSON and browser storage. `ReaderModeHintPreferenceTest` checks disabling, failed writes and leaving settings during an accepted save. Run `READER-HINT-01` on API35 and API37: rotate ten times, reopen the same and another book, restart the app, then disable/re-enable hints. Only first use or a real mode/direction change should display a hint. Duplicate selections must still save reading preferences, and the page must remain unchanged.

`ContinuousViewportTest` bounds the first visible long-page request to the scroll-axis viewport, including RTL right-edge coordinates and the first image after a header. `CONTINUOUS-01` requires actual scrolling, rotation, renderer logs and screenshots. Original-panel acceptance remains separate; a continuous-reader improvement does not close all of #62.

`ContinuousViewportChangesTest` mounts a real Compose lazy list and checks equal-offset page changes, remeasurement without scrolling and unchanged-viewport deduplication. Compare the original long-image fixture on the old and final APK, keeping sampling settings identical. Record transient low-resolution previews separately from persistent blur after settling.

Core `VisibleImageRequestsTest` checks final-viewport conflation, A/B/A version isolation, duplicate geometry and explicit reloads. JVM `VisibleImageRequestsConcurrencyTest` submits 200,000 concurrent requests. UI `ReaderTileFallbackTest` also suspends obsolete native tile work and requires sharp tiles for the final viewport, not merely whole-page preview coverage. Repeat the original fast page-jump and back-and-forth scrolling sequence on the physical device; queue tests do not establish device acceptance.

For Android page sharing, run UI `ReaderPageShareStateTest` and `PageShareButtonTest`, then device `AndroidPageShareTest`. These cover the clicked page and unchanged bytes, repeated clicks, fetch failure/retry, cancellation, accessible busy state, image MIME and the provider's narrow read-only URI. Run `SHARE-01` on the final APK and cancel the system chooser without sending. Local-file coverage does not prove online-server availability or a specific receiving app.

For chapter navigation, run `LocalFirstBookApiTest`, `ReaderSiblingTest`, `ReaderSiblingStateTest`, and `SiblingStatusContentTest` in UI JVM tests. SQLite `LocalLibraryManagerIntegrationTest` covers imported decimal chapter labels, rescans, and both sibling boundaries. Check partial downloads, online read-list order, query failure/retry, and unchanged current-page progress. Use original reporter data separately from synthetic fixtures.

For Android provider compatibility, run `SafChannelTest` and `AndroidArchiveAccessTest` on a dedicated emulator. These cover seekable and pipe-backed providers, bounded temporary copies, cache eviction, corrupt archives, permissions, free-space limits, and cancellation cleanup. Also import and open a CBZ and EPUB through the real folder picker. Preserve existing app data during package installation.

`LocalContentProgressRefreshTest` checks progress refresh on return, listener lifecycle, search during initial load, delayed results and errors, and a non-cancellable old read. Repeat the return and search flows on Android using local books.

For local-series navigation, SQLite `LocalLibraryManagerIntegrationTest` checks local single-book and multi-book series with a non-root server user selected, including pagination, read-status filtering, current-user progress and exclusion of other servers' downloads. `OneshotEmptySeriesTest` checks empty results, request failures, manual retry and series-event reload. Repeat a local series-card click on Android with the same selected user; opening a book directly or testing only root misses this path.

For archive-format changes, run offline `ArchiveFormatRegressionTest`, `ComicArchiveServiceTest`, and `ArchiveCacheBoundaryTest`, plus Android `AndroidComicArchiveTest`. Cover ZIP/RAR/7z with mismatched suffixes, COPY/LZMA/LZMA2 and solid 7z, reverse reads, persistent-cache reuse, cache pressure, provider timeouts, encryption, invalid paths, CRC errors, and cancellation. UI `ArchiveMessagesTest` checks complete error-resource coverage and wrapped-error presentation.

Optional real-file acceptance stays outside the repository. Set `KOMELIA_QA_ORIGINAL_ARCHIVE` and `KOMELIA_QA_REFERENCE_ARCHIVE` for desktop `OriginalArchiveAcceptanceTest`. On Android, grant the test folder through the app's picker, then supply `qa.originalArchiveUri` and `qa.referenceArchiveUri` as instrumentation arguments to compare all 59 entries in the #67 sample. Without fixtures these acceptance tests are skipped, not passed. Verify actual first/middle/last pages, backwards navigation, re-entry, restart progress and both UI languages separately from byte comparisons.

`PosterGridDensityTest` changes the setting against an actual Compose grid. `LayoutTest` checks density defaults and touch-bound sizing. Repeat slider changes, rotation, and restart on Android; cover local, home, series, book, collection, and read-list grids.

`CardWidthPersistenceTest` delays an earlier save and covers leaving settings during a write. `SettingsStateWrapperTest` verifies serialized updates of different preferences and failed-save state. Domain browser tests use the same Compose foundation runtime version as the consuming UI, with Skiko packaged by the Compose Gradle plugin.

`ReaderTileFallbackTest` exercises the real tile pipeline with delayed full-frame generation: whole-page coverage survives zoom-out, previews are reused across zoom/pan, crop reload replaces preview pixels, and page close retires owned pixels once. `TileFallbackSizeTest` checks the 768-pixel longest-edge limit without upscaling small images. Android `AndroidReaderImageLifetimeTest` also checks real bitmap gap filling and translucent tile alpha; a preview must not be composited beneath already loaded transparent pixels. Use a synthetic high-resolution image for native decoding, rapid zoom/pan, and exit/re-entry checks. ONNX panel detection and reporter-device acceptance remain separate from renderer validation.

`ReaderSystemBarsEffectTest` exercises the Compose reader lifecycle: hide both system bars during reading, restore them while controls are shown, hide again when controls close, and restore on disposal. Repeat with Android gesture navigation, three-button navigation and tablet-sized layouts; the mocked window contract does not prove OEM taskbar behavior.

`RetainedPageLoadTest` in shared UI tests covers navigation cancellation, bounded spread windows, eviction, shutdown, and retry without discarding successful neighboring pages. `ThemeTest` checks OLED background, base surface, and dim surface independently.

For PANELS mode, run `PanelLoadLifetimeTest`, `PanelViewportTest`, `ReaderPanelPrefetchTest`, and `PanelPrerenderSettingsTest` through UI tests. These cover in-flight page reuse, shutdown cleanup, bounded lookahead, the whole-page transition, shared pixel budgets, foreground priority, raster-equivalent cache keys, and the actual setting controls. SQLite `PanelPrerenderSettingsIntegrationTest` covers migration from version 15, JSON defaults, and reopening all supported counts. On Android, use a synthetic multipage comic with the actual panel detector, test counts 0/1/2, cross-page navigation, sampling changes, exit/re-entry, and restart persistence. Confirm `reused pre-rendered viewport` in debug logs independently of model-detection completion. Original reporter files and physical-device acceptance remain separate checks.

`TilingReaderImageLifetimeTest` in shared UI common tests suspends a real domain reader resize while requesting crop reload or shutdown. It checks that native images stay open until the operation finishes and that a shared original/processed image is released only once. These integration tests use the UI module's existing Compose/Skiko test runtime through `:komelia-ui:allTests`.

Run `./gradlew :komelia-app:androidApp:connectedDebugAndroidTest` with only the dedicated test emulator connected for `AndroidReaderImageLifetimeTest`. It verifies that an outgoing frame can still draw a retired Android bitmap. This is separate from the common/JVM tests and does not require a real server or private media.

On Android, use a synthetic multipage CBZ with white borders. Verify crop on/off, fast forward/backward navigation, single/double-page layout, pinch zoom and panning, sampling changes, reader mode changes, and exit/re-entry. Check both process/crash logs and actual page rendering. For OLED, sample unobstructed reader-background pixels; elevated settings panels intentionally retain distinct surface colors. Do not infer physical-panel power behavior from emulator RGB values.

## Login readiness and EPUB sibling state

`MainScreenIdentityTest` checks that login sessions have different navigation keys while serialization retains the current key. `SessionNavigationLifetimeTest` mounts real nested Voyager navigators, logs out, and opens another server with the same library screen key. The old library model must be disposed. Repeat A/B/A/B on Android and verify both the selected library and the all-libraries contents.

`ReaderSiblingStateTest.reopeningUsesSavedProgressInsteadOfTheDetailScreensSnapshot` passes an unread navigation snapshot while the content API contains page 2. Reopening must restore page 2. Use a non-final page for device acceptance; completed books intentionally reopen at their beginning.

`BookProgressRefreshTest` checks initial detail entry and return from a reader with no progress event. Both must refresh saved progress without adding duplicate event subscriptions. On-device acceptance must check both the restored reader page and the percentage displayed on the retained detail screen.

For EPUB search and footnotes, run TTU’s `tests/reading-context.test.mjs` and Komga’s `tests/footnote.test.mjs` through their browser suites. On Android, search a Japanese word that spans adjacent ruby elements using both its spelling and its reading. In both engines tap same-chapter and cross-chapter notes with duplicate fragment IDs, then use system Back and check the original paragraph.

TTU's `npm run test:browser` compiles the production styles and checks document scroll ownership with real wheel input. It requires Playwright resolvable by Node and a compatible browser, supplied through the QA environment's `NODE_PATH` and `CHROME_BIN` when needed. Missing browser tooling is blocked, not passed. Follow this focused regression with actual EPUB scrolling, bookmark save, Back and reopen on the final APK.

`OnlineLoginCoordinatorTest`, `LoginViewModelTest`, `LoginHttpRetryTest`, and `DefaultServerUrlResolverTest` cover route readiness, time budgets, retry classification, cancellation, and stale results. Run UI, domain-core, and shared-app `allTests`. The shared-app Wasm tests package Skiko through the Compose plugin, as UI and domain-core tests do.

`komga-webui` tests cover sibling lookup failures, independent directions, retries, stale responses, disposal, and self-references. The eight chapter-scroll gesture tests remain separate. On a dedicated Android emulator, use a controlled local service for cold login, restore, timeout and cancellation, then cross-book EPUB failure and retry. Real accounts and daily application data are outside this fixture.

`EpubReaderSessionTest` covers bridge requests after close, delayed results, and a fresh session on re-entry. Native acceptance must start a delayed sibling retry, confirm the request reached the service, press Back, reopen the same book before the response arrives, and verify that no late request loads another book. A standalone JavaScript disposal test cannot prove that native exit actually retires the document. Wait for the WebView's visual-state callback before injected touch tests and assert trusted touch delivery, including two simultaneous pointers for pinch cases.

## Server announcements

`AnnouncementsViewModelTest` covers server-content order and fields, empty feeds, request errors, and coroutine cancellation without an update-client dependency. JVM Compose `AnnouncementsContentTest` checks the server notice and empty state without application release sections. For device validation, use an authorized server-admin session to open Server settings / Announcements, then verify App settings / App updates independently. Non-admin accounts cannot open server settings; do not change permissions merely to pass a test.

## Surface material and EPUB implementation selection

Run `APPEARANCE-01` through `APPEARANCE-03` and `EPUB-IMPL-01` from the regression catalog. `SurfaceStyleIntegrationTest` covers V17/V18 to V19 migration, legacy checksums, fresh data and reopen. `SurfaceStyleBrowserStorageTest` covers legacy browser JSON and persistence. `AppearancePreferenceTest` covers rapid choices, failure/retry, obsolete failures and writes accepted before leaving settings.

`KomeliaPageScaffoldTest` mounts real Compose layout with an empty toolbar and verifies identical first-item position/scroll range across materials. `GlassScrollBudgetTest` checks overlapping scroll owners, the settle interval and disposal. `ReducedMaterialMotionTest`, `DropdownChoiceFocusTest`, and `SettingsScreenLayoutTest` cover material motion, anchor focus and responsive layout. `BrowsePageHeaderTest` checks equal destination-header height with optional actions and native selection/click semantics for glass toolbar choices. `LayoutTest` checks Classic scroll elevation and zero Glass scroll elevation. `ChromeContentTest` checks stable composition across material changes. `KomeliaPageScaffoldTest` also checks edge-to-edge backgrounds, single consumption of nested cutout insets and equal scroll ranges with a safe inset. `EpubDisplayTest` checks zero default extra top spacing and preservation of explicit spacing. `GlassContrastTest` bounds neutral backdrop tones; it does not replace rendered contrast inspection on every device.

`ImageReaderToolbarTest` compares actual settings/back button pixels, 48dp touch bounds and settings clicks. Both EPUB packages have rendered toolbar fixtures under `tests/reader-toolbar.*`; they mount the production component through Vite. Komga `npm test` and TTU `npm run test:browser` cover narrow layout, action dispatch, translated labels, overflow actions, Escape and restored keyboard focus. These browser tests require the existing Playwright runtime and `CHROME_BIN`; run TTU's browser tests separately from `npm run check`. Native smoke tests must open image, PDF and both EPUB implementations, then exercise the visible settings/TOC/overflow controls and reader exit. Component fixtures do not prove the host bridge or safe-area integration.

For runtime performance, prewarm both modes on the same APK/device/content and keep all raw repetitions. Report P95 and modern/legacy Android jank counters separately; do not select the best repetition or substitute emulator statistics for the physical-device gate. Record idle rendered-frame counts with reading controls hidden and memory before/after repeated entries. Run native accessibility with TalkBack enabled; UI hierarchy inspection alone is not screen-reader operation.

`PopupSemanticsBrowserTest` mounts a real browser viewport and requires the main accessibility tree
to keep updating after repeated popup and dialog dismissal. `ImageLoadingBrowserTest` exercises
Coil decoding against the selected Web Skiko runtime. Run `:komelia-ui:wasmJsBrowserTest` after any
Web runtime change. Its Karma configuration enables software WebGL and allows real frame waits;
without a rendering context, a viewport can exist without producing semantics. A visible popup
closing or a JVM focus test does not establish a working browser accessibility tree. The dependency
boundary and actual browser evidence are recorded in [the verification report](../verification/liquid-glass-20261022.md).

`PosterGridDensityTest.tabletGridDoesNotStretchTheDefaultCoverToHalfThePage` measures a real 740dp grid beside a tablet navigation rail. `CoverCaptionFontScaleTest` requires a complete supporting line at 130% font scale. `BottomBulkActionsLayoutTest` requires the inline actions to remain below content and above the reserved navigation area. Repeat both 840dp default density and 360dp large-font captions on the final APK.

`ReaderKeyboardFocusEffectTest` mounts a delayed page key target and requires the first navigation key to reach it. Focus must be requested only after the viewport is measured; a wrapper that changes an early return can otherwise request focus before the target exists. `SearchGlassSamplingTest` checks input-focus sampling pauses. All five main destinations must retain the same selected navigation material. On a dedicated emulator, compare the bars over both plain and illustrated content, inspect capture pauses during scrolling and editing, and recheck Light, Dark, OLED and reduced transparency. `GlassContrastTest` checks both text contrast and visible backdrop variation; GPU rendering still needs the runtime check.

## Recent reading and glass overlays

Run `HomeFeaturedBookTest`, `RecentlyReadBooksTest` and `ReadingOverviewFilterTest` for real read-date order, completed books, unknown page counts, local-folder isolation, failures and cancellation. The view-model test returns without an SSE event or configured Home groups. `HomeGroupPickerLayoutTest` opens Classic and Glass menus, scrolls to the final group and selects it; menu content must support intrinsic measurements. On the final APK, read a non-final page, return, reopen and confirm progress; also complete a synthetic book and check that it remains in recent reading. Custom Home groups must retain their saved queries and selected scope.

`ModalSheetLayoutTest` mounts an expanded glass sheet and requires its final row to remain visible after the native sheet offset. Material and clipping must follow the translated content, including the drag handle.

`ModalSheetAppearanceTest` pauses capture before a backdrop frame exists and requires a readable light sheet. Repeat focused local search followed by filters on the final APK. Komga `tests/reader-settings.test.mjs` mounts the production settings sheet and checks control contrast across Classic, Glass and reduced-transparency palettes, plus settings callbacks and Escape. Repeat the sheet inside the native WebView; a toolbar fixture alone does not exercise its nested Vuetify theme.

`NavigationSelectionTest` renders the bottom bar in Light, Dark and OLED, changes the selected destination and checks the rounded marker's contrast and native selection semantics. `BottomNavigationMotionTest` checks the rendered selection transition, reduced motion and rapid taps; `ModernReadingGeometryTest` checks phone anchors within one logical pixel and narrow RTL touch targets. Inspect the final APK at compact and tablet widths, including large text and reduced transparency. Exercise all five destinations and confirm the classic bar reserves the system navigation inset separately.

Run `PopupSemanticsBrowserTest` against the actual Wasm browser viewport after changing shared overlay material. Its first-party case opens glass menus and dialogs, repeats dismissal and checks that the main accessibility tree still updates in glass and opaque fallback modes. On Android, inspect dialog, menu and sheet backgrounds over illustrated content; verify Back/Escape, focus, text entry, both EPUB readers and both UI languages separately. Browser semantics and emulator captures do not complete physical-device or TalkBack acceptance.

`LibrarySeriesEmptyStateTest` distinguishes empty libraries, filters and searches. On Android, check the search empty-state title and description above the open keyboard at 360dp and 130% font scale.

`BrowseHeaderLayoutTest` checks one-row title/search/filter layouts at 360dp and 130% font scale, inline search focus, query retention and focus restoration after view options close. Run `BROWSE-HEADER-01` on the final APK: switch library scope and content type, change page size and filters, then exercise local source/sort/search and global search result type. Check compact and tablet widths without losing any of the existing controls.

`DestinationResponseTest` holds the Compose clock after selection and requires the target destination and detail screen on the next frame. Rapid choices must retain the newest target. Compare complete, prewarmed device repetitions before making a frame-time claim; emulator GPU overflow buckets and ADB-generated scroll statistics are not physical-device measurements.

Komga `tests/toc.test.mjs` mounts the production TOC in a browser. It checks expansion-button geometry, transparent backgrounds, long titles, keyboard expansion and independent chapter navigation. Repeat the nested-TOC flow inside the final Android WebView; component tests do not validate the native publication bridge.

## Compact reading layouts and chapter entry

`SeriesReadingHeaderLayoutTest` keeps the reading action below the cover and title. `SeriesReadingTargetTest` resolves resume targets outside visible filters/pages and skips missing remote copies. `BookAvailabilityTest` preserves access to cached copies. `ReaderHostNavigationTest` checks the nested detail-to-reader return stack and mounts the actual TabNavigator lifetime boundary to detect reader-model disposal when its hidden detail pane is removed. `EpubChapterNavigationTest` covers resource names, anchors and transient initial locators. Run `READING-LAYOUT-01` and `EPUB-CHAPTER-01` on the final APK for actual Back, resize, TOC and reading-position behavior.

`ReadingLayoutGeometryTest` measures the full-width reading action and compact cover inside its grid cell. `CoverCaptionFontScaleTest` also checks equal title alignment. `BrowseOptionsLayoutTest` keeps Done visible while long filter content scrolls. Recheck the final APK at 390dp and at 360dp with 130% font scale, then compare the 834dp and 1440dp pane insets.

TTU `tests/reader-native-exit.test.mjs` mounts the reader and checks native exit, ordered saves, manual bookmarks, and save and close failures. `TtuExitSessionTest` checks repeated Back and session retirement. `ReaderHostNavigationTest` checks that normal and incognito readers have separate screen models. `TtuIncognitoSettingsTest` checks that editing incognito settings preserves the automatic bookmark preference. On the final Android APK, turn a page and immediately press Back, then reopen the book. Repeat with a delayed save, a save failure and retry, and incognito reading followed by normal reading.

`SqliteBusyRecoveryTest` holds an external SQLite write lock, checks the busy failure, then verifies that later transactions can commit and roll back. Repeat the save-and-retry path in the native reader; the database test does not exercise the WebView bridge.

TTU `tests/reader-settings.test.mjs` mounts the production settings component. It checks theme-sample colors, balanced theme columns, font selection and Escape focus, view-mode selection semantics and narrow overflow. Its continuous-reader fixture also checks explicit chapter/anchor entry and unchanged ordinary bookmark restoration. Keep these checks separate from native WebView, TalkBack and physical-device acceptance.

TTU `tests/reader-bookmark-roundtrip.test.mjs` exercises the production continuous bookmark calculator through repeated restores with fractional scroll boundaries, horizontal and vertical writing, and custom reading-point offsets. Repeat no-scroll exit and reopen on the final Android package and compare the saved locator; browser results alone do not establish native WebView behavior.

`FullPageControlGeometryTest` measures actual Compose bounds against the approved control references at density 1. It covers footer variants, cover and metadata columns, catalog rows, settings rows, search tabs, filter fields, reader modes, switches, the image toolbar and live page badge. It also exercises callbacks, compact-paint touch expansion and label ink at 360dp with 130 percent text. `ModernReadingGeometryTest` measures navigation and search; `ReadingLayoutGeometryTest` retains the layout contracts. Reference canvases and per-page scope are recorded in [the control measurements](../design/modern-ui-20261030/MEASUREMENTS.md).

TTU's geometry case uses `startBuiltReaderToolbarServer`, which builds the fixture with the production Vite pipeline. This checks the bundled Svelte CSS order as well as development rendering. The ordinary shared server retains the Komga entry by default; TTU supplies its bootstrap entry explicitly. Native comparisons retain original PNGs and record each display's consumed cutout and navigation regions. Publication text, cover content and capability-dependent rows remain real; compare their shared controls relative to the corresponding parent rather than stretching the entire runtime image.

For HarmonyOS ZIP or page presentation changes, run `scripts/harmony-test.sh` from the HarmonyOS module and the device suite including `ArchiveRuntime`. With both debug HAPs installed, the focused native check is `hdc shell aa test -b io.github.sakurasm.komeliaintl -m entry_test -s unittest OpenHarmonyTestRunner -s class ArchiveRuntime -s timeout 30000 -w 45`. Compare identical Store and Deflate image sets, retry a damaged last page and reopen at the last successfully displayed page. On an emulator without Reader Kit, opening a local EPUB must leave the app alive with an availability message. Test reading, notes, typography and progress separately on supported hardware.

For HarmonyOS interaction changes, include narrow and standard portrait screens and a landscape reader. Check the series batch button bounds, long press and Back, the position of the jump action above the status line, and download completion and removal while Local is retained. Use a fixture account to check edit hydration, an unavailable metadata response, a delayed failed save and navigation with a dirty draft. Run the device suite with a standard series visible in the first library results so the series selection assertions execute.

For HarmonyOS browsing, cover the first and last volume, decimal order and library boundaries in LocalContent tests. On the device, switch grid/list views, check the combined search count with and without remote results, try a query with no matches, and verify local source and sort labels. Open the download tab directly, move between volumes, and confirm the reader and incognito menu remain reachable on a narrow phone. Drag a read-list item and restore its position with the arrow before saving. Check collection pagination with more than one page.

For HarmonyOS visual regression, capture both clients with the same fixture, language, theme, viewport, reading position and navigation preferences. Compare each page separately for layout, spacing, type, color and control appearance. Record differing state alongside screenshots. A screenshot similarity score cannot verify gestures, semantics or accessibility. Keep captures and device logs outside Git.

Exercise light, dark and OLED status icons, large text, detail Back, rapid slider drags, share cancellation and cache clearing while a page is retained. Check failed download retry and cancel destructive actions on a fixture account. Test EPUB notes, selection sharing, keyboard avoidance, Chinese layout and reduced motion on hardware with Reader Kit.

# Development map

## Design references

[Versioned design concepts](../design/README.md) record selected visual directions, Screen mappings, and implementation boundaries. Generated images are design targets, not runtime or performance evidence.

## Product surfaces

| Surface | Entry area | Main dependencies | Build alias |
|---|---|---|---|
| Android app | `komelia-app/androidApp` | shared app, UI, domain, offline, SQLite, WebView, ONNX | `androidDebug`, `androidRelease` |
| Desktop app | `komelia-app/desktopApp` | shared app, UI, domain, offline, SQLite, VIPS, WebView, ONNX | `desktopRun`, `desktopJar`, installer aliases |
| Wasm app | `komelia-app/webApp` | shared app, UI, domain, offline, Wasm database/decoder, WebView | `komfWebUI` |
| Shared composition root | `komelia-app/shared` | UI, domain, offline, database transaction, WebView | consumed by applications |
| Komf browser extension | `komelia-komf-extension` | extension app/background/content/popup/shared modules | `komfExtensionChrome`, `komfExtensionFirefox` |
| EPUB readers | `komelia-epub-reader/komga-webui`, `komelia-epub-reader/ttu-ebook-reader` | Vue/Vite and Svelte/Vite packages embedded as app resources | `buildEpubReaders` |

## Core modules

| Area | Responsibility | Must not own |
|---|---|---|
| `komelia-ui` | Compose screens, presentation state, navigation, shared resources, design system, reader UI | database implementation or platform package wiring |
| `komelia-domain/core` | application behavior, repositories/contracts, Komga-facing orchestration | Compose UI |
| `komelia-domain/komga-api` | Komga API models and client boundary | screen state or storage implementation |
| `komelia-domain/offline` | download/cache behavior, local-folder indexing, offline APIs, and platform content extraction | platform UI |
| `komelia-infra/database/*` | transactions and SQLite/Wasm persistence implementations | user interaction policy |
| `komelia-infra/image-decoder/*` | shared decoder contract and VIPS/Wasm implementations | reader navigation state |
| `komelia-infra/webview` | platform WebView bridge used by EPUB and web content | publication business rules |
| `komelia-infra/onnxruntime/*` | image enhancement API and JVM implementation | UI preference ownership |
| `komelia-infra/jni` | native resource loading and bindings | domain workflows |
| `third_party/*` | vendored/submodule dependencies | fork-specific application fixes |

## Dependency direction

Applications assemble platform implementations and depend on shared app/UI/domain modules. UI consumes domain contracts and selected infrastructure abstractions. Domain code may expose infrastructure contracts used for transactions, decoding, and inference, but must remain free of Compose presentation state. Platform implementations stay in Android, JVM, or Wasm source sets.

Some Gradle project dependencies are not a textbook layered graph because shared interfaces and implementations are split across modules. Before moving a type, inspect every `build.gradle.kts` consumer and source-set actual implementation rather than relying only on directory names.

Local-folder libraries enter through `komelia-ui/.../settings/local`, are orchestrated by `komelia-domain/offline/.../local/LocalLibraryManager`, and reuse the offline SQLite repositories and reader APIs. Android storage access and hourly background work live in the offline Android source set; JVM folder/archive implementations live in the JVM source set; Wasm exposes the unsupported boundary explicitly.

## Optional MangaBaka metadata

Series-facing application APIs return `KomeliaSeries`, which preserves the Komga series fields and adds nullable MangaBaka metadata. Remote series and collection queries enrich their results only when Komf and MangaBaka are enabled. `MangaBakaMetadataLoader` limits optional requests to three seconds, preserves cancellation, and reports an unavailable-metadata notice while retaining the base catalog. Local and offline series remain independent of Komf and return no MangaBaka enrichment.

The settings flag is stored by `KomfSettingsRepository`; fork migration V18 adds it without changing published V1–V17 migrations. Series detail, linking dialogs and Komf settings live in the shared UI's `mangabaka` packages. Treat fetched titles, descriptions and tags as catalog content; application controls use synchronized English and Simplified Chinese resources.

## Build and dependency surfaces

- `settings.gradle.kts` is the module registry and repository policy.
- `gradle/libs.versions.toml` is the dependency catalog.
- Root `build.gradle.kts` owns native preparation and public build aliases.
- `.node-version` declares the local Node version; the Release workflow currently declares a different Node version.
- `.gitmodules` lists native and UI submodules. Initialize recursively for native/package builds.
- `cmake/` builds native dependencies for supported host/target combinations.
- `scripts/macos/build-native.sh` builds macOS image, PDF and CPU ONNX libraries from the pinned sources, then stages their dependency closure for desktop packaging. `macos-validation.yml` builds both architectures without publishing a Release. The macOS EPUB WebView routes resources through a per-reader loopback endpoint.
- `.github/workflows/release-desktop.yml` builds and starts Linux/Windows installers before uploading them to a draft Release.
- `.github/workflows/desktop-compatibility.yml` validates Linux/Windows native builds and installed-package WebView/media probes on pull requests without publishing.
- `.github/workflows/android-native-validation.yml` builds the remaining Android native architectures and checks installed x86, x86_64 and translated ARMv7 packages. It also tests same-process Android activity relaunch on x86_64; `scripts/CheckAndroidNativeAbis.java` checks the packaged library set and ELF architecture.
- Android APKs are split by ABI with a universal fallback. `scripts/stage-android-release.mjs` stages four standalone ABI APKs and a universal APK for GitHub by default, or an update manifest and universal APK when ABI APKs are hosted separately. `AndroidAppUpdater` selects a supported ABI and checks its SHA-256 before committing the installer session.

Linux startup loads system WebKit first. When that succeeds, `DesktopAppModule` tells
`VipsSharedLibraries` to reuse the loaded system GLib family. Loading bundled GObject or GIO
against a different system GLib can fail with missing symbols. Without an available WebView,
the decoder retains its bundled-library path. Windows keeps its bundled dependencies.
The Linux build also prioritizes the builder's system GLib pkg-config files. Release builds
therefore compile against Bookworm's GLib 2.74 headers instead of selecting newer APIs from the
bundled GLib headers. `cmake/check-linux-glib-abi.sh` rejects native consumers with GLib symbols
missing from that baseline. The bundled GLib source and revision remain unchanged.

The desktop smoke scripts require the `Application dependencies initialized` log event as well
as a visible window. Inspect the captured page too: startup error windows are still visible
windows. The Linux CI fixture prepares a desktop-menu directory and a private D-Bus session
with a test keyring; it does not change application credential storage.
`scripts/verify-linux-installer.sh` owns fixture preparation, installation, and native probes.
The desktop workflow can repeat installation checks on an existing artifact after verifying its
hash and confirming that application sources and the selected platform's build steps did not change.

## Detailed catalog lists

`komelia-ui/.../common/cards/CompactBookRow.kt` renders search, local and volume rows with fitted covers, actual reading/download status and existing menus. `BookDetailedListCard` uses 96dp compact, 112dp regular and 132dp search minimum rows; long titles and larger text can increase their height. Master rows use a 64dp cover slot, ordinary compact rows an 80dp slot, and search results a 76dp cover. `SeriesMasterToolbar` keeps the series identity together and exposes sorting, filters and page size through the existing menu. `DetailedListCardLayout.kt` remains available to other detailed-card consumers. Read lists retain `BookLazyCardGrid` selection, reordering and pagination.

`ReadingBookHeader` and `ReadingActionFooter` compose book and oneshot details. The footer keeps one primary reading action and places it beside progress at full width; book and oneshot overflow menus retain incognito reading and read-list actions. Series and collection switching shares the volume toolbar, and wide detail panes keep their responsive cover and footer insets. `BookReadingNavigationState` loads the existing manifest TOC or adjacent volumes while preserving previous/next direction. `SeriesScreen` retains the list scroll state and opens a nested detail pane when at least 680dp remains beside the navigation rail. `DestinationContent` owns the detail typography at the current width. `readerHostNavigator` opens readers outside that pane and retains the destination stack. Book detail screen keys use a distinct prefix so disposing a hidden pane cannot dispose a newly created reader model for the same book. `SeriesReadingTarget` resolves available reading targets across the whole series, independently of visible filters and pages.

`MobileReadingSettings` groups existing settings screens. `LocalDownloadTasks` consumes `OfflineDownloadsState` scoped to `LocalContentViewModel`; pause, retry and cancel retain their existing task owners. Reader overlays share `ReaderModeHintPreference` with global image settings. The approved targets and implementation evidence are under [reading experience v2](../design/reading-experience-v2-20261029/README.md).

### Android launcher and compact navigation

`MainActivity` plays `LaunchMotion` once on a cold launcher start while the app initializes. The system window draws the first mark on the same background. The launch screen fades out when the login controls or Home are ready. If Home data takes longer, it exposes navigation and an in-page loading indicator. Restored activities skip the intro and reduced motion uses a static mark. Android initializes WebView when a reader first needs it. On compact Android windows, `MobileFloatingDock` uses the shared glass material in Liquid Glass mode. `MainScreen` lets pages scroll behind the dock and applies its measured height at the end of scrolling content. The dock reuses the five destinations and their selection animation. Larger windows use the navigation rail.

### Android reader and search validation

- `komelia-domain/core/src/androidMain/kotlin/snd/komelia/AndroidWindowState.kt` controls reader system bars; preserve system navigation by default and hide it only for explicitly selected EPUB immersion.
- `komelia-ui/src/commonMain/kotlin/snd/komelia/ui/reader/image/common/ReaderBackAction.kt` defines mobile PDF's controls-then-exit Back behavior.
- `komelia-ui/src/commonMain/kotlin/snd/komelia/ui/reader/epub/EpubContent.kt` keeps the mobile EPUB WebView edge-to-edge without consuming `WindowInsets.ime`, while `EpubScreen.kt` forwards safe-area and conflated IME bottom insets (`--komelia-ime-bottom`) to WebView overlays so soft-keyboard presentation does not resize or re-paginate the reader.
- Local and global search share `SearchTextField`; long placeholders remain one line. Runtime checks are in [Android device validation](../harness/android-device-validation.md).

- `EpubDisplaySettings` stores native EPUB immersion and extra top spacing separately from web reader preferences; database migration V15 preserves existing reader settings. Current defaults use automatic safe-area handling with zero additional spacing; explicit custom spacing is retained.
- `EpubBackground.kt` maps Komga/TTU reading themes to the native margin background; Android WebView initialization happens once per created view so theme recomposition does not reload the book.
- Standalone Android update discovery is enabled independently of self-installation. `AppUpdatesViewModel` exposes manual checks and retry states; `StartupUpdateChecker` preserves the opt-out and daily throttle. Debug update actions open the download page.

Android Lanczos3 and Mitchell upsampling use the cancellable, premultiplied-alpha `PixelUpsampler` in `komelia-infra/image-decoder/shared`. `AndroidReaderImage` applies it to frames and padded source tiles on the background image pipeline; output tile sizes stay bounded while zooming. Desktop/Wasm sampling choices remain platform-specific.

Local-library index removal deletes reading progress before books and series inside a database transaction. Refresh, exclusion, and library removal share that cleanup; source files are never deleted by index cleanup. SQLite integration tests cover external file/folder deletion, preserved progress, and rollback.

## Optional surface material

`AppSurfaceStyle` is independent of `AppTheme`. SQLite migration V19 adds `surface_style` and `reduce_transparency`; browser `AppSettings` supplies legacy defaults. `AppearancePreference` serializes/coalesces accepted choices and exposes save failure/retry without discarding a newer selection.

`GlassSurface.kt` owns all experimental Haze 2.0.1 APIs. Each backdrop captures content separately from controls; Haze's default `Behind` selection excludes ancestor sources. `KomeliaPageScaffold` measures optional toolbars, preserving content scroll range while allowing content beneath floating chrome. Android capability checks and reduced transparency select solid surfaces. `GlassSamplingBudget` pauses sampling during active scrolling and resumes after 250ms of idle time; its owners are released when their composition leaves. All main destinations share one material and navigation geometry, including mobile search. While capture is paused, Haze retains the last available frame in the current backdrop scope; it resumes after scrolling or editing settles. This avoids changing the chrome to an opaque panel during each gesture. The retained frame is released with the scope.

The two EPUB bundles import `komelia-epub-reader/shared/chrome-appearance.mjs` and its scoped CSS. Both Gradle npm build tasks declare the shared directory as an input, so chrome-only changes invalidate the embedded HTML bundles. `getChromeAppearance` is an optional host bridge, and only elements marked `data-komelia-chrome` receive material styles. `RetainedEpubReader` owns the selected reader implementation so changing the EPUB preference applies to the next entry into the same book.

`ImageReaderToolbar` owns the compact image/PDF header. It uses the existing standard icon button with 20dp glyphs and platform touch targets. EPUB's `EpubReaderToolbar.vue` and TTU `book-reader-header.svelte` use the shared CSS for a full-width top bar, two-line titles and matching action sizes. Secondary actions stay in accessible overflow menus; their reading, bookmark and settings callbacks remain in the parent readers. Native layout continues to own WebView safe insets.

`ReaderModePicker` presents immutable mode selections and callbacks; `CompactReaderModes` adapts the existing reader states and preserves atomic paged-mode changes. `ImageReaderProgressBadge` is read-only. `SettingsOverlay` supplies its values from the same paged spreads, panel metadata or continuous pages used by the progress sliders, without adding a progress write path.

The [immersive glass references](../design/immersive-glass-20261025/README.md) guide the shared presentation layer. `HomeViewModel` loads up to 20 recently read books independently of configured Home groups, including completed and unfinished books. `RecentlyReadBooks.kt` merges the selected catalog and its local-folder libraries by real read date and book identity. The overview replaces the exact default reading queries in All; configured groups remain selectable and stored unchanged. Re-entering Home reloads saved progress even without an SSE event. `HomeFeaturedBook` chooses the latest started, unfinished book within the visible scope, including books whose page count is unknown. `ContinueReadingHero` uses a small full-ratio cover and its own sibling backdrop scope; browsing and settings backgrounds remain neutral. `BookReadingProgress` supplies a clamped fraction for covers, chapter rows and reading controls. An unfinished book with an unknown page count returns no fraction, so the UI uses a status label instead of inventing a percentage. EPUB details use the book title. A failed cover load keeps a compact placeholder without removing the title or reading controls. `KomeliaPageScaffold` keeps the detail reading bar outside the captured scrolling content so it can sample the content beneath it. The navigation display order is separate from persisted `AppDestination` ordinals. The hero keeps progress above a full-width reading action; `ContinueReadingHeroLayoutTest` measures the actual controls.

`SeriesViewModel.initialize` and `ReadListViewModel.initialize` refresh retained book lists on re-entry so progress does not depend on receiving an SSE event while the reader is visible. Series reload also refreshes its independent reading target. `CatalogProgressRefreshTest` verifies refresh without duplicate event subscriptions.

`SettingsScreenLayout` keeps the active form and navigation composition movable across its responsive breakpoint; focus and popup owners are retained instead of disposed during a resize. `SettingsScreenLayoutTest` checks lifecycle continuity and updated content.

`SettingsSection` provides solid form groups and `SettingsChoiceRow` switches between horizontal and stacked labels according to available width and font scale. `GlassSurfaceDecoration` draws neutral material edges; it does not add scene artwork or simulated colored reflections. Reduced transparency and unsupported renderers retain the solid material path with the same glass outline. Glass tint and backdrop grading preserve readable text while transmitting content variation; control surfaces use a 24dp blur radius. The updated EPUB toolbar CSS is scoped to chrome attributes and leaves publication styling and progress handling unchanged. TTU keeps its primary toolbar on one row and moves secondary actions into the existing menu; touch targets remain at least 48px.

Mobile poster density defaults to 3 columns below 840dp, 4 below 1200dp and 6 above it, while still scaling with the persisted density setting. The compact Android series grid uses tighter margins and gutters, with reading progress below the artwork. `CoverCardCaption` and `ReadingCoverCaption` reserve height for the system font scale. Desktop poster grids retain adaptive widths. `BottomBulkActionsPanel` is an inline footer shared by series, collections and read lists. Their content uses the remaining column height; the footer reserves the navigation inset.

Shared chrome uses `KomeliaChromeStyle` for 24dp blur, a cool tint and fine borders. `KomeliaChromeContent` scopes readable foreground colors without rebuilding its content. Native navigation, menus and reader controls share these rules with EPUB chrome CSS. `BrowsePageHeader` unifies destination and mobile settings headers; main destinations use `KomeliaPageScaffold` so header effects are siblings of the content capture. `ChromeFilterChip` retains native selection semantics; reading-mode chips use the reading palette for explicit selection. Glass toolbars have no scroll elevation. `LocalPageTopInset` and `KomeliaSafeTopBar` let the background reach the status area while controls consume the cutout inset once. Page titles use a stable base without an outer glass capsule. Android page headers use a single frosted layer over the title row and status inset in Glass mode. Nested toolbars reuse the surrounding material. Reader controls keep their separate floating layout. EPUB keeps native safe-area ownership and defaults additional top spacing to zero. See the [shared glass verification](../verification/shared-glass-20261027.md).

`ReadingDesign` records the approved frame geometry. Home owns its query and scroll state in `HomeContent`, its group picker in `HomeBrowseHeader`, and previews in `HomeContentSections`. Outside macOS, wide series pages keep selected-book identity while switching between the tablet list and desktop grid. `DestinationContent` scopes reading-detail typography without recreating the reader. Outside macOS, desktop utilities remain available from the brand control. Integrated window controls, offline status and F5 remain available on desktop. See the [measurement contract](../design/modern-ui-20261030/MEASUREMENTS.md).

On macOS, `MacDesign` defines the compact navigation and page sizes. `MacToolbarSlotHost` displays the active page's search or home group picker in the window toolbar; each page retains its own query and filter state. macOS book and series details use separate pages. The macOS EPUB reader keeps its publication settings while centering the WebView, and its title-bar exit calls the reader session's existing back handler. `EpubChromeAppearance.isMacOS` selects the compact toolbar in both embedded EPUB readers; older hosts retain the standard toolbar.

`EpubChromeAppearance.isAndroid` enables paper-colored floating controls on compact Android viewports in TTU and Komga EPUB. Both engines supply the current publication theme to the shared toolbar CSS. The Liquid Glass setting enables backdrop blur in supported WebViews, while reduced transparency uses an opaque paper surface. The native WebView retains ownership of system insets. Komga keeps sibling-book navigation in the overflow menu on these viewports. TTU expands its progress bar to fit the extra chapter and auto-scroll controls at 640–839 pixels and shows character counts when the reader enables them.

Android browse and settings pages place the measured header inset inside their scrolling content. This leaves the first row below the toolbar at rest and lets rows supply its blurred backdrop as they scroll. Collection and read-list details use the same backdrop scaffold.

## Web rendering compatibility

Wasm configurations use the `compose-web` core-library version to include the semantics-owner fix
for CMP-9368/CMP-10623. Android and JVM retain `compose-multiplatform`; Material3 retains its own
version. The override lives in the root Gradle build and does not change submodule revisions.

The Web Skiko bindings and JavaScript/Wasm runtime must use the same `skiko-web` version. Skiko
0.153 publishes the runtime as the `skiko-runtime` variant of `skiko-wasm-js`; the older Compose
Gradle plugin otherwise requests the obsolete standalone runtime module. Keep that variant
selection paired with the Wasm dependency override. Remove the overrides when the shared stable
Compose stack contains the accessibility fix. Browser popup and bitmap-decoder tests guard this
boundary; a successful Wasm compile alone does not verify the runtime pairing.

`BasicAppDialog`, the dropdown and exposed-menu wrappers, `KomeliaModalBottomSheet` and the tooltip wrappers apply the same glass material in native overlay windows. They share the owning content's Haze sources and retain native focus, selection and dismissal behavior. Reduced transparency uses opaque material. Main navigation retains its white selection light and adds a rounded position marker plus a bold label. Material icons use the Rounded family; the reader keeps lightweight outline controls. Filled input fields use the shared rounded shape on all four corners.

`KomeliaModalBottomSheet` retains a themed base when focused search pauses backdrop capture or no frame is available. Komga EPUB's `ReaderSettingsSheet` presents settings with the host application's light/dark palette; `EpubReader` keeps the existing setting writes and publication updates. Reading-theme swatches remain independent of the chrome palette. Native sheets and EPUB popups use 96 percent tint coverage while navigation keeps the lighter glass treatment. Native sheets scope the application palette so controls retain the actual accent.

`BrowseOptionsButton` groups content type, page size and advanced filters. Scope selection, search and the common status, sort and layout controls remain directly available. On Android, `BrowseSearchHeader` uses the Home title row for Libraries, Local and Search. Search opens in that row and closing it retains the query. Other browse layouts keep the persistent search field. Existing screen models own query, filter and paging state. Combined search keeps series and book coverage separate and omits apparent totals when more pages exist.

`SingleLayerPageTransition` presents the requested destination or detail screen immediately. It animates only the incoming layer, keeps initial content visible and respects reduced motion. Navigation must not wait for the outgoing page to fade before composing the requested screen. Backdrop capture scopes and the Balanced glass-quality profile remain unchanged.

Komga EPUB's `TocListItem` owns separate chapter and expansion buttons. Expansion uses a transparent 48px control with a 20px chevron, an accessible label and expanded state. Chapter titles wrap within the available width. `TocList` owns the opened groups; the reader still owns navigation and progress.

## Personal reading data, stats, and EPUB study features

- Domain contracts and pure logic live under `komelia-domain/core/src/commonMain/kotlin/snd/komelia/reader/` (`ReaderAnnotation`, `ReaderAnnotationExport`, `ReaderBookmark`, `ReadingStats`, `ReadingStatsAggregator`, `ReadingSessionTracker`, and `ReaderDataBackup`).
- `ReaderAccount.kt` scopes personal repositories by primary server and user. `ReaderAccountTest` checks portable backups and account collisions. The UI Wasm suite runs `ReaderStorageTest` against browser localStorage.
- SQLite adds migrations V23 (`book_title`, `book_author`, `deleted_at`, `sync_version`), V24 (`READER_BOOKMARK`), and V25 (`READING_SESSION`, `READING_COMPLETION`, `READING_GOAL`), with matching browser storage repositories in `komelia-infra/database/wasm`.
- `NotesHubScreen` (`komelia-ui/.../study/`) provides cross-book highlight/note search, filters, Markdown/Obsidian export, editing/deletion, and direct book jump from the Home shortcut card.
- `PersonalDataBackupScreen` (`komelia-ui/.../settings/backup/`) handles JSON export and validated preview/conflict/tombstone-safe import from Settings without exporting credentials or local paths.
- `ReadingStatsScreen` (`komelia-ui/.../reader/stats/`) and `rememberReaderSessionEffect` (`komelia-ui/.../reader/session/`) track foreground reading time, daily goals, streaks, and annual heatmaps across Image and EPUB readers.
- `komelia-epub-reader/shared/{reading-estimate.mjs,bookmarks.mjs}` drive remaining chapter read-time estimation and multi-bookmark matching/pull-down gesture handling across both `komga-webui` and `ttu-ebook-reader`, communicating with native hosts via `EpubImmersionBridge`, `EpubStudyBridge`, and `EpubBookmarkBridge`.

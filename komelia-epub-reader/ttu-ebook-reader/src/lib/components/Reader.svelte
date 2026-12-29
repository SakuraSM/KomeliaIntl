<script lang="ts">
  import {
    applyImeBottomInset,
    createViewportGuard,
    parseImeBottomCommand,
    prefersReducedChromeMotion,
    refreshChromeAppearance,
    resolveReaderViewportDimensions,
    shouldSuppressImeViewportResize,
  } from "../../../../shared/chrome-appearance.mjs";
  import {chapterTextOffset, normalizeChapterHref} from '../../../../shared/annotation-utils.mjs';
  import {nativeExitErrorMessage} from '$lib/components/reader/native-exit';
  import {
    debounceTime,
    distinctUntilChanged,
    EMPTY,
    filter,
    fromEvent,
    map,
    merge,
    ReplaySubject,
    scan,
    share,
    shareReplay,
    skip,
    startWith,
    Subject,
    switchMap,
    take,
    takeWhile,
    tap,
    timer
  } from 'rxjs';
  import {quintInOut} from 'svelte/easing';
  import {fly} from 'svelte/transition';
  import {
    faSpinner
  } from '@fortawesome/free-solid-svg-icons';
  import BookReader from '$lib/components/book-reader/book-reader.svelte';
  import type {AutoScroller, BookmarkManager, PageManager} from '$lib/components/book-reader/types';
  import MessageDialog from '$lib/components/message-dialog.svelte';
  import {watchNativeExit} from '../../../../shared/native-exit';
  import {readingOffset} from '$lib/functions/epub-search-text';
  import FootnoteDialog from '$lib/components/reader/FootnoteDialog.svelte';
  import StyleSheetRenderer from '$lib/components/style-sheet-renderer.svelte';
  import Fa from 'svelte-fa';
  import {
    autoBookmark$,
    autoBookmarkTime$,
    autoPositionOnResize$,
    avoidPageBreak$,
    annotationsByBook$,
    bookId$,
    bookReaderKeybindMap$,
    confirmClose$,
    customReadingPointEnabled$,
    customThemes$,
    firstDimensionMargin$,
    serifFontFamily$,
    sansFontFamily$,
    fontSize$,
    furiganaStyle$,
    hideFurigana$,
    hideSpoilerImage$,
    hideSpoilerImageMode$,
    horizontalCustomReadingPosition$,
    lineHeight$,
    loadExternalSettings,
    manualBookmark$,
    multiplier$,
    pageColumns$,
    secondDimensionMaxValue$,
    selectionToBookmarkEnabled$,
    showCharacterCounter$,
    skipKeyDownListener$,
    theme$,
    verticalCustomReadingPosition$,
    verticalMode$,
    viewMode$,
    writingMode$
  } from '$lib/data/store';
  import BookReaderHeader from '$lib/components/book-reader/book-reader-header.svelte';
  import {
    readerImageGalleryPictures$,
    toggleImageGalleryPictureSpoiler$,
    updateImageGalleryPictureSpoilers$
  } from '$lib/components/book-reader/book-reader-image-gallery/book-reader-image-gallery';
  import BookReaderImageGallery
    from '$lib/components/book-reader/book-reader-image-gallery/book-reader-image-gallery.svelte';
  import {
    getChapterData,
    nextChapter$,
    sectionList$,
    sectionProgress$,
    type SectionWithProgress,
    tocIsOpen$
  } from '$lib/components/book-reader/book-toc/book-toc';
  import ConfirmDialog from '$lib/components/confirm-dialog.svelte';
  import {type BookData, type BookmarkData,} from '$lib/data/books-db';
  import {type Dialog, dialogManager} from '$lib/data/dialog-manager';
  import {PAGE_CHANGE, SKIPKEYLISTENER} from '$lib/data/events';
  import {logger} from '$lib/data/logger';
  import {availableThemes} from '$lib/data/theme-option';
  import {ViewMode} from '$lib/data/view-mode';
  import loadBookData from '$lib/functions/book-data-loader/load-book-data';
  import {reduceToEmptyString} from '$lib/functions/rxjs/reduce-to-empty-string';
  import {tapDom} from '$lib/functions/rxjs/tap-dom';
  import {clickOutside} from '$lib/functions/use-click-outside';
  import {isMobile$} from '$lib/functions/utils';
  import {onKeydownReader} from '../../on-keydown-reader';
  import {onDestroy, onMount, tick} from 'svelte';
  import {
    clearRange,
    getParagraphToPoint,
    getRangeForUserSelection,
    getReferencePoints,
    pulseElement
  } from '$lib/functions/range-util';
  import {externalFunctions, type NativeReaderBookmarkDto} from "$lib/external";
  import ReaderChrome from '$lib/components/reader/ReaderChrome.svelte';
  import ReaderNavigationDrawer from '$lib/components/reader/ReaderNavigationDrawer.svelte';
  import SelectionActionToolbar from '$lib/components/reader/SelectionActionToolbar.svelte';
  import HighlightActionPopover from '$lib/components/reader/HighlightActionPopover.svelte';
  import AnnotationNoteModal from '$lib/components/reader/AnnotationNoteModal.svelte';
  import ReaderAnnotationLayer from '$lib/components/reader/ReaderAnnotationLayer.svelte';
  import {
    buildReaderSearchIndex,
    createAnnotationFromRange,
    createBookmarkDataFromCharacter,
    getSelectionToolbarState,
    searchReaderIndex,
    type ReaderSearchResult,
    type SelectionToolbarState
  } from '$lib/functions/reader-interactions';
  import {
    DEFAULT_READER_ANNOTATION_STYLE,
    DEFAULT_READER_HIGHLIGHT_COLOR,
    type ReaderAnnotation,
    type ReaderAnnotationStyle,
  } from '$lib/data/reader-annotation';
  import {
    deleteStudyAnnotation,
    exportStudyAnnotationsMarkdown,
    loadStudyAnnotations,
    saveStudyAnnotation,
    studyAnnotations$,
  } from '$lib/data/study-annotations';
  import {refreshTypographyState, typographyState$} from '$lib/data/typography';
  import {
    ANNOTATION_MARK_CSS,
    getStudyNavigationSuppressUntil,
    setStudyInteractionActive,
    setStudyNavigationCooldown,
    shouldBlockReaderNavigation,
  } from '../../../../shared/annotation-utils.mjs';
  import {
    createPullDownBookmarkRecognizer,
    extractReadableExcerpt,
    findMatchingBookmark,
    resolveBookmarkTargetCharacter,
  } from '../../../../shared/bookmarks.mjs';
  import {buildTypographyCss} from '../../../../shared/typography.mjs';
  import {
    AdaptiveSpeedTracker,
    DEFAULT_SPEED_STORAGE_KEY,
    countReadableUnits,
    estimateChapterRemainingMinutes,
    extractReadableText,
    formatChapterRemainingLabel,
  } from '../../../../shared/reading-estimate.mjs';
  import {TtuJumpHistory} from '$lib/functions/jump-history';
  import {
    deviceStatus$,
    immersionState$,
    refreshDeviceStatus,
    refreshImmersionState,
  } from '$lib/data/immersion';
  import {getLocale, t} from '$lib/i18n';

  interface Props {
    onSettingsClick: () => void;
    settingsOpen?: boolean;
    onCloseSettings?: () => void;
  }

  let {onSettingsClick, settingsOpen = false, onCloseSettings}: Props = $props();

  const MIN_AUTOSCROLL_MULTIPLIER = 1;
  const PROGRESS_PRECISION = 2;
  const ACTION_FEEDBACK_OPACITY = 0.5;
  const ACTION_FEEDBACK_DURATION_MS = 500;
  const READER_TOAST_DURATION_MS = 1800;
  const SEARCH_DEBOUNCE_MS = 180;
  const READER_CHROME_CENTER_ZONE_MIN = 0.25;
  const READER_CHROME_CENTER_ZONE_MAX = 0.75;

  let showHeader = $state(false);
  let isBookmarkScreen = $state(false);
  let showFooter = $state(false);
  $effect(() => {
    if (showHeader || showFooter) void refreshChromeAppearance();
  });
  let exploredCharCount = $state(0);
  let bookCharCount = $state(0);
  let autoScroller: AutoScroller | undefined = $state();
  let bookmarkManager: BookmarkManager | undefined = $state();
  let pageManager: PageManager | undefined = $state();
  let bookmarkData: Promise<BookmarkData | undefined> = $state(Promise.resolve(undefined));
  let previousBookmarkWrite: Promise<undefined> = Promise.resolve(undefined);
  let customReadingPointTop = $state(-2);
  let customReadingPointLeft = $state(-2);
  let customReadingPoint = $state($verticalMode$
    ? $verticalCustomReadingPosition$
    : $horizontalCustomReadingPosition$);
  let customReadingPointScrollOffset = $state(0);
  let customReadingPointRange: Range | undefined = $state();
  let lastSelectedRange: Range | undefined = $state();
  let lastSelectedRangeWasEmpty = $state(true);
  let isSelectingCustomReadingPoint = $state(false);
  let showCustomReadingPoint = $state(false);
  let storedExploredCharacter = $state(0);
  let hasBookmarkData = $state(false);
  let frozenPosition = $state(-1);
  let skipFirstFreezeChange = $state(false);
  let showReaderImageGallery = $state(false);
  let fullscreenAvailable = $state(false)
  let isAutoScrollerEnabled = $state(false);
  let selectionToolbarState: SelectionToolbarState | undefined = $state();
  let activeMarkPopover: {
    annotation: ReaderAnnotation;
    rect: {left: number; top: number; right: number; bottom: number; width: number; height: number};
  } | undefined = $state();
  let hadSelectionAtPointerDown = false;
  let activeHighlightColor = $state(DEFAULT_READER_HIGHLIGHT_COLOR);
  let activeHighlightStyle: ReaderAnnotationStyle = $state(DEFAULT_READER_ANNOTATION_STYLE);
  let noteEditorState: {annotation: ReaderAnnotation; isNew: boolean; showCard: boolean} | undefined = $state();
  let pendingInitialAnnotationId = $state<string | null>(null);
  let studyBusy = $state(false);
  let rawSearchQuery = $state('');
  let searchQuery = $state('');
  let activeSearchResultId: string | undefined = $state();
  let readerToastMessage = $state('');
  let savingQuoteCard = false;
  let bookBookmarks = $state<NativeReaderBookmarkDto[]>([]);
  let pullBookmarkState = $state({active: false, deltaY: 0, progress: 0, armed: false});
  const pullBookmarkRecognizer = createPullDownBookmarkRecognizer();
  const jumpHistory = new TtuJumpHistory();
  let jumpReturnTarget: number | null = $state(null);
  let skipNextJumpObservation = false;
  const chapterSpeedTracker = new AdaptiveSpeedTracker({storageKey: DEFAULT_SPEED_STORAGE_KEY});
  const chapterReadableUnitsCache = new Map<string, number>();
  let chapterUnitsPerMin = $state(chapterSpeedTracker.getUnitsPerMinute());
  let lastRemainingChapterKey = '';
  let lastRemainingMinutes: number | null = null;
  let isReaderWindowFocused = $state(typeof document === 'undefined' ? true : !document.hidden);

  let initPromise = initialize();

  const queuedReaderImageGalleryPictures = new Map<string, boolean>();

  const rawBookData$ = new ReplaySubject<BookData | undefined>(1)

  async function initialize() {

    let bookData: BookData | undefined;
    try {
      bookData = await externalFunctions.getBookData();
      const [, initialFocusId, fsAvailable, bookmarks] = await Promise.all([
        bookData?.id
          ? loadStudyAnnotations(bookData.id).catch((error) => {
              logger.warn(error);
              return [];
            })
          : Promise.resolve([]),
        externalFunctions.consumeInitialAnnotationId().catch(() => null),
        externalFunctions.isFullscreenAvailable(),
        externalFunctions.getBookBookmarks().catch((error) => {
          logger.warn(error);
          return [];
        }),
      ]);
      bookBookmarks = bookmarks;
      pendingInitialAnnotationId = initialFocusId;
      fullscreenAvailable = fsAvailable;

    } catch (error: any) {
      const message = t('Error loading book: {message}', {message: error.message});

      logger.warn(message);

      dialogManager.dialogs$.next([
        {
          component: MessageDialog,
          props: {
            title: t('Load Error'),
            message
          }
        }
      ]);
    } finally {
      rawBookData$.next(bookData);
    }
  }

  const initBookmarkData$ = rawBookData$.pipe(
    tap((rawBookData) => {
      if (!rawBookData) return;
      bookmarkData = externalFunctions.getBookmark();
    }),
    reduceToEmptyString()
  );

  const bookData$ = rawBookData$.pipe(
    switchMap((rawBookData) => {
      if (!rawBookData) return EMPTY;

      sectionList$.next(rawBookData.sections || []);

      return loadBookData(
        rawBookData,
        '.book-content',
        document,
        $viewMode$ === ViewMode.Paginated,
        hideSpoilerImageMode$.getValue()
      );
    }),
    shareReplay({refCount: true, bufferSize: 1})
  );

  const viewportSync$ = new Subject<void>();
  const viewportGuard = createViewportGuard(() => viewportSync$.next());
  const resize$ = merge(
    fromEvent(window, 'resize'),
    visualViewport ? fromEvent(visualViewport, 'resize') : EMPTY,
    viewportSync$,
  ).pipe(share());

  const containerViewport$ = resize$.pipe(
    startWith(undefined),
    scan<unknown, {width: number; height: number}>(
      (previous) =>
        resolveReaderViewportDimensions(
          {
            windowWidth: window.innerWidth,
            windowHeight: window.innerHeight,
            visualWidth: visualViewport?.width,
            visualHeight: visualViewport?.height,
            imeActive: document.documentElement.dataset.komeliaImeOpen === 'true',
            noteModalOpen: viewportGuard.blocked(
              Boolean(noteEditorState) || document.documentElement.dataset.komeliaImeOpen === 'true',
              window.innerWidth,
              window.innerHeight,
            ) || Boolean(noteEditorState),
          },
          previous.width > 0 && previous.height > 0 ? previous : undefined,
        ),
      {width: 0, height: 0},
    ),
    distinctUntilChanged((a, b) => a.width === b.width && a.height === b.height),
    shareReplay({refCount: true, bufferSize: 1}),
  );

  const containerViewportWidth$ = containerViewport$.pipe(
    map((d) => d.width),
    distinctUntilChanged(),
  );

  const containerViewportHeight$ = containerViewport$.pipe(
    map((d) => d.height),
    distinctUntilChanged(),
  );

  const themeOption$ = theme$.pipe(
    map(
      (theme) =>
        availableThemes.get(theme) || $customThemes$[theme] || availableThemes.get('light-theme')
    ),
    filter((o): o is NonNullable<typeof o> => !!o),
  );

  const backgroundColor$ = themeOption$.pipe(map((o) => o.backgroundColor));

  const collectReaderImageGallerySpoilerToggles$ = toggleImageGalleryPictureSpoiler$.pipe(
    tap((readerImageGalleryPicture) => {
      queuedReaderImageGalleryPictures.set(
        readerImageGalleryPicture.url,
        readerImageGalleryPicture.unspoilered
      );

      updateImageGalleryPictureSpoilers$.next();
    }),
    reduceToEmptyString()
  );

  const handleUpdateImageGalleryPictureSpoilers$ = updateImageGalleryPictureSpoilers$.pipe(
    debounceTime(250),
    tap(() => {
      $readerImageGalleryPictures$ = $readerImageGalleryPictures$.map((galleryPicture) => {
        const picture = galleryPicture;

        if (queuedReaderImageGalleryPictures.has(picture.url)) {
          picture.unspoilered = queuedReaderImageGalleryPictures.get(picture.url)!;
        }

        return picture;
      });

      queuedReaderImageGalleryPictures.clear();
    }),
    reduceToEmptyString()
  );

  const backgroundStyleName = 'background-color';
  const setBackgroundColor$ = backgroundColor$.pipe(
    tapDom(
      () => document.body,
      (backgroundColor, body) => body.style.setProperty(backgroundStyleName, backgroundColor),
      (body) => body.style.removeProperty(backgroundStyleName)
    ),
    reduceToEmptyString(),
  );

  const writingModeStyleName = 'writing-mode';
  const setWritingMode$ = writingMode$.pipe(
    tapDom(
      () => document.documentElement,
      (writingMode, documentElement) =>
        documentElement.style.setProperty(writingModeStyleName, writingMode),
      (documentElement) => documentElement.style.removeProperty(writingModeStyleName)
    ),
    reduceToEmptyString(),
  );

  const sectionData$ = sectionProgress$.pipe(
    map((sectionProgress) => [...sectionProgress.values()]),
  );

  const textSelector$ = fromEvent(document, 'selectionchange').pipe(
    debounceTime(200),
    tap(() => {
      if (noteEditorState) {
        return;
      }
      const currentSelected = window.getSelection()?.toString() || '';

      if (!currentSelected && lastSelectedRangeWasEmpty) {
        lastSelectedRange = undefined;
        selectionToolbarState = undefined;
      } else if (currentSelected) {
        activeMarkPopover = undefined;
        lastSelectedRange = window.getSelection()?.getRangeAt(0);
        selectionToolbarState = getSelectionToolbarState(window, lastSelectedRange);
        lastSelectedRangeWasEmpty = false;
      } else {
        lastSelectedRangeWasEmpty = true;
        selectionToolbarState = undefined;
      }
    }),
    reduceToEmptyString()
  );


  $effect(() => {
    if ($tocIsOpen$) {
      autoScroller?.off();
    }
  })

  $effect(() => {
    if (bookCharCount) {
      document.dispatchEvent(new CustomEvent(PAGE_CHANGE, {detail: {exploredCharCount}}));
      externalFunctions.reportReaderActivity();
    }
    if (skipNextJumpObservation) {
      skipNextJumpObservation = false;
    } else {
      jumpReturnTarget = jumpHistory.onProgressObserved(exploredCharCount);
    }
  });

  $effect(() => {
    document.dispatchEvent(new CustomEvent(PAGE_CHANGE, {detail: {bookCharCount}}))
  });

  $effect(() => {
    if (showCustomReadingPoint) {

      pulseElement(customReadingPointRange?.endContainer?.parentElement, 'add', 1);

      fromEvent(document, 'click')
        .pipe(skip(1), take(1))
        .subscribe(() => {
          showCustomReadingPoint = false;
          pulseElement(customReadingPointRange?.endContainer?.parentElement, 'remove', 1);
        });
    }
  })
  $effect(() => {
    if (frozenPosition !== -1 && exploredCharCount >= frozenPosition) {
      if (skipFirstFreezeChange) {
        skipFirstFreezeChange = false;
      } else {
        frozenPosition = -1;
      }
    }
  })


  let isPaginated = $derived($viewMode$ === ViewMode.Paginated);
  let readingProgressPercent = $derived(getReadingProgressPercent(exploredCharCount, bookCharCount));
  let readingProgressLabel = $derived(formatReadingProgress(exploredCharCount, bookCharCount));
  let activeChapterLabel = $derived(getActiveChapterLabel($sectionData$));
  let activeChapterUnits = $derived(computeActiveChapterUnits($sectionData$, exploredCharCount));
  let currentBookmarkTarget = $derived(getCurrentReaderBookmarkTarget($sectionData$, exploredCharCount, bookCharCount));
  let currentMatchingBookmark = $derived(findMatchingBookmark(bookBookmarks, currentBookmarkTarget));
  $effect(() => {
    if (activeChapterUnits.reliable && activeChapterUnits.chapterKey) {
      const nextRate = chapterSpeedTracker.observeProgress({
        chapterKey: activeChapterUnits.chapterKey,
        readUnits: activeChapterUnits.readUnits,
        nowMs: Date.now(),
      });
      if (nextRate !== chapterUnitsPerMin) {
        chapterUnitsPerMin = nextRate;
      }
    }
  });
  let chapterRemainingMinutes = $derived.by(() => {
    const previousMinutes = activeChapterUnits.chapterKey && activeChapterUnits.chapterKey === lastRemainingChapterKey
      ? lastRemainingMinutes
      : null;
    return estimateChapterRemainingMinutes({
      totalUnits: activeChapterUnits.totalUnits,
      readUnits: activeChapterUnits.readUnits,
      unitsPerMin: chapterUnitsPerMin,
      reliable: activeChapterUnits.reliable,
      previousMinutes,
    });
  });
  $effect(() => {
    if (activeChapterUnits.reliable && activeChapterUnits.chapterKey) {
      lastRemainingChapterKey = activeChapterUnits.chapterKey;
      lastRemainingMinutes = chapterRemainingMinutes;
    }
  });
  let chapterRemainingLabel = $derived(
    formatChapterRemainingLabel(chapterRemainingMinutes, getLocale())
  );
  let currentBookId = $derived($rawBookData$?.id || '');
  let currentBookAnnotations = $derived($studyAnnotations$);
  let readerSearchIndex = $derived(buildReaderSearchIndex($bookData$?.htmlContent || '', $rawBookData$?.sections));
  let searchResults = $derived(searchQuery.trim() ? searchReaderIndex(readerSearchIndex, searchQuery) : []);
  let activeSearchResult = $derived(searchResults.find((result) => result.id === activeSearchResultId));
  let cardTheme = $derived<'light' | 'sepia' | 'dark'>(
    $theme$.includes('dark') || $theme$.includes('black') || $theme$.includes('gray')
      ? 'dark'
      : $theme$.includes('ecru')
        ? 'sepia'
        : 'light'
  );
  let hasOverlayOrStudyUi = $derived(
    Boolean(
      selectionToolbarState ||
      activeMarkPopover ||
      noteEditorState ||
      $tocIsOpen$ ||
      showReaderImageGallery ||
      $skipKeyDownListener$ ||
      settingsOpen ||
      isSelectingCustomReadingPoint
    )
  );

  let previousStudyActive = false;
  $effect(() => {
    setStudyInteractionActive(hasOverlayOrStudyUi);
    if (previousStudyActive && !hasOverlayOrStudyUi) {
      setStudyNavigationCooldown();
    }
    previousStudyActive = hasOverlayOrStudyUi;
  });

  $effect(() => {
    const hidden = typeof document !== 'undefined' && document.hidden;
    if (hidden || !isReaderWindowFocused || hasOverlayOrStudyUi) {
      chapterSpeedTracker.pause();
    } else {
      chapterSpeedTracker.resume();
    }
  });

  $effect(() => {
    let blurTimer: number | undefined;
    const onVisibility = () => {
      isReaderWindowFocused = !document.hidden;
    };
    const onBlur = () => {
      if (blurTimer !== undefined) {
        window.clearTimeout(blurTimer);
      }
      blurTimer = window.setTimeout(() => {
        blurTimer = undefined;
        if (document.hasFocus()) {
          return;
        }
        isReaderWindowFocused = false;
      }, 0);
    };
    const onFocus = () => {
      if (blurTimer !== undefined) {
        window.clearTimeout(blurTimer);
        blurTimer = undefined;
      }
      isReaderWindowFocused = !document.hidden;
    };
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('blur', onBlur);
    window.addEventListener('focus', onFocus);
    return () => {
      if (blurTimer !== undefined) {
        window.clearTimeout(blurTimer);
      }
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('blur', onBlur);
      window.removeEventListener('focus', onFocus);
    };
  });

  $effect(() => {
    void currentBookId;
    chapterSpeedTracker.resetBaseline();
    lastRemainingChapterKey = '';
    lastRemainingMinutes = null;
  });

  async function writeStudy<A>(write: () => Promise<A>): Promise<A | undefined> {
    if (studyBusy) return;
    studyBusy = true;
    try {
      const result = await write();
      if (result == null) throw new Error('Study bridge unavailable');
      return result;
    } catch {
      showReaderToast(t('Save failed'));
    } finally {
      studyBusy = false;
    }
  }

  let previousNoteModalOpen = false;
  $effect(() => {
    const isOpen = Boolean(noteEditorState);
    if (!previousNoteModalOpen && isOpen) {
      viewportGuard.hold({width: window.innerWidth, height: window.innerHeight});
    }
    if (previousNoteModalOpen && !isOpen) {
      viewportSync$.next();
    }
    previousNoteModalOpen = isOpen;
  });

  $effect(() => {
    void refreshChromeAppearance().catch(() => {});
    let lastWidth = window.innerWidth;
    const onResize = () => {
      if (
        shouldSuppressImeViewportResize({
          imeActive: document.documentElement.dataset.komeliaImeOpen === 'true',
          modalOpen: Boolean(noteEditorState),
          width: window.innerWidth,
          previousWidth: lastWidth,
        })
      ) {
        return;
      }
      lastWidth = window.innerWidth;
      void refreshChromeAppearance().catch(() => {});
    };
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  });

  $effect(() => {
    const typographyCss = buildTypographyCss($typographyState$, '.book-content');
    const fullCss = `${ANNOTATION_MARK_CSS}\n${typographyCss}`;
    let styleEl = document.getElementById('komelia-ttu-typography') as HTMLStyleElement | null;
    if (!styleEl) {
      styleEl = document.createElement('style');
      styleEl.id = 'komelia-ttu-typography';
      document.head.appendChild(styleEl);
    }
    styleEl.textContent = fullCss;
  });

  $effect(() => {
    bookmarkData.then((data) => {
      hasBookmarkData = !!data;
      storedExploredCharacter = data?.exploredCharCount || 0;
    })
  })

  $effect(() => {
    const query = rawSearchQuery;
    const timeout = setTimeout(() => {
      searchQuery = query;
      if (!query.trim()) {
        activeSearchResultId = undefined;
      }
    }, SEARCH_DEBOUNCE_MS);

    return () => clearTimeout(timeout);
  });

  $effect(() => {
    if (activeSearchResultId && !searchResults.some((result) => result.id === activeSearchResultId)) {
      activeSearchResultId = undefined;
    }
  });

  $effect(() => {
    if (!autoScroller) {
      isAutoScrollerEnabled = false;
      return;
    }

    const subscription = autoScroller.wasAutoScrollerEnabled$.subscribe((isEnabled) => {
      isAutoScrollerEnabled = isEnabled;
    });

    return () => subscription.unsubscribe();
  });

  /** Experimental Code - May be removed any time without warning */

  $effect(() => {
    document.dispatchEvent(new CustomEvent(SKIPKEYLISTENER, {detail: $skipKeyDownListener$}))
  });

  $effect(() => {
    const className = 'reader-horizontal-mode';

    document.body.classList.toggle(className, !$verticalMode$);

    return () => document.body.classList.remove(className);
  });

  onMount(() => {
    // settings = await SettingsStore.getSettingsStore();
    document.addEventListener('click', openFootnote, true);
    document.addEventListener('ttu-action', handleAction, false)
    document.addEventListener('pointerdown', handleDocumentPointerDown, true);
    document.addEventListener('touchstart', handlePullTouchStart, {passive: true});
    document.addEventListener('touchmove', handlePullTouchMove, {passive: true});
    document.addEventListener('touchend', handlePullTouchEnd, {passive: true});
    document.addEventListener('touchcancel', handlePullTouchCancel, {passive: true});

    let stopped = false;
    void refreshImmersionState().catch((error) => logger.warn(error));
    void refreshTypographyState().catch((error) => logger.warn(error));
    void refreshDeviceStatus().catch((error) => logger.warn(error));
    const deviceStatusTimer = window.setInterval(() => {
      if ($immersionState$.statusBarEnabled) {
        void refreshDeviceStatus().catch(() => {});
      }
    }, 30_000);

    void (async () => {
      while (!stopped) {
        try {
          const command = await externalFunctions.waitForReaderCommand();
          if (stopped || !command) break;
          const imeBottomDp = parseImeBottomCommand(command);
          if (imeBottomDp !== null) {
            const applied = applyImeBottomInset(imeBottomDp);
            if (applied === 0) {
              viewportSync$.next();
            }
            continue;
          }
          if (command === 'page_next') {
            goToNextPage();
          } else if (command === 'page_prev') {
            goToPreviousPage();
          }
        } catch (error) {
          logger.warn(error);
          break;
        }
      }
    })();

    const nextChapterSub = nextChapter$.subscribe((chapterId) => {
      if (!chapterId) return;
      const targetSection = $sectionData$?.find((section) => section.reference === chapterId);
      const toChar = targetSection?.startCharacter ?? exploredCharCount;
      jumpReturnTarget = jumpHistory.recordJump(exploredCharCount, toChar, true);
    });

    const stopExit = watchNativeExit({
      waitForRequest: () => externalFunctions.waitForReaderExit(),
      leave: leaveReader,
      onError: error => logger.error(error),
    });

    return () => {
      stopped = true;
      window.clearInterval(deviceStatusTimer);
      nextChapterSub.unsubscribe();
      stopExit();
      viewportGuard.reset();
      applyImeBottomInset(0);
    };
  });

  function openFootnote(event: MouseEvent) {
    if (hasOverlayOrStudyUi || window.getSelection()?.toString().trim()) return;
    const link = event.target instanceof Element ? event.target.closest<HTMLAnchorElement>('.book-content a[href][data-reader-footnote]') : null;
    if (!link?.dataset.readerFootnote) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    setStudyNavigationCooldown();
    autoScroller?.off();
    link.focus({preventScroll: true});
    dialogManager.dialogs$.next([{component: FootnoteDialog,
      props: {text: link.dataset.readerFootnote, paperColor: $backgroundColor$, inkColor: $themeOption$.fontColor}}]);
  }

  function handleAction({detail}: any) {
    if (!detail.type) {
      return;
    }
    if (detail.type === 'skipKeyDownListener') {
      skipKeyDownListener$.next(detail.params.value);
    }
  }

  /** Experimental Code - May be removed any time without warning */

  onDestroy(() => {
    setStudyInteractionActive(false);
    document.removeEventListener('click', openFootnote, true);
    document.removeEventListener('ttu-action', handleAction, false);
    document.removeEventListener('pointerdown', handleDocumentPointerDown, true);
    document.removeEventListener('touchstart', handlePullTouchStart);
    document.removeEventListener('touchmove', handlePullTouchMove);
    document.removeEventListener('touchend', handlePullTouchEnd);
    document.removeEventListener('touchcancel', handlePullTouchCancel);

    readerImageGalleryPictures$.next([]);
  });

  function handleUnload(event: BeforeUnloadEvent) {
    return event;
  }


  async function completeBook() {
    if (!$rawBookData$) {
      return;
    }

    const wasAutoscrollerEnabled = autoScroller?.wasAutoScrollerEnabled$.getValue();

    showHeader = false;
    autoScroller?.off();

    const diffToComplete = Math.max(0, bookCharCount - exploredCharCount)
    const wasCanceled = await new Promise((resolver) => {
      dialogManager.dialogs$.next([
        {
          component: ConfirmDialog,
          props: {
            dialogHeader: t('Complete Book'),
            dialogMessage: diffToComplete
              ? t('Complete this book and record {count} characters as read?', {count: diffToComplete})
              : t('Complete this book?'),
            resolver
          }
        }
      ]);
    });

    if (wasCanceled) {
      if (wasAutoscrollerEnabled) {
        autoScroller?.toggle();
      }

      return;
    }

    dialogManager.dialogs$.next([
      {
        component: '<div/>',
        disableCloseOnClick: true
      }
    ]);

    try {
      await externalFunctions.completeBook()
      dialogManager.dialogs$.next([]);

      merge(fromEvent(document, 'pointerup'), timer(10000))
        .pipe(take(1))
        .subscribe(() => {
        });
    } catch (message: any) {
      dialogManager.dialogs$.next([
        {
          component: MessageDialog,
          props: {
            title: t('Error'),
            message: t('Error completing book: {message}', {message})
          }
        }
      ]);
    }
  }

  function copyCurrentProgress(currentProgress: string) {
    try {
      navigator.clipboard.writeText(currentProgress);
    } catch (error: any) {
      logger.error(`Error writing Progress to Clipboard: ${error.message}`);
    }
  }

  function getReadingProgressPercent(currentCharacterCount: number, totalCharacterCount: number) {
    if (!totalCharacterCount) {
      return 0;
    }

    return Math.min(100, Math.max(0, (currentCharacterCount / totalCharacterCount) * 100));
  }

  function formatReadingProgress(currentCharacterCount: number, totalCharacterCount: number) {
    if (!totalCharacterCount) {
      return '';
    }

    return `${currentCharacterCount} / ${totalCharacterCount} ${getReadingProgressPercent(
      currentCharacterCount,
      totalCharacterCount
    ).toFixed(PROGRESS_PRECISION)}%`;
  }

  function getActiveChapterLabel(sectionData: SectionWithProgress[] | undefined) {
    if (!sectionData?.length) {
      return t('Loading');
    }

    const [mainChapters, currentChapterIndex] = getChapterData(sectionData);
    const activeChapter = mainChapters[currentChapterIndex] || sectionData[sectionData.length - 1];

    return activeChapter?.label || t('Current chapter');
  }

  function computeActiveChapterUnits(
    sectionData: SectionWithProgress[] | undefined,
    explored: number,
  ): { chapterKey: string; totalUnits: number; readUnits: number; reliable: boolean } {
    if (!sectionData?.length) {
      return { chapterKey: '', totalUnits: 0, readUnits: 0, reliable: false };
    }
    const [mainChapters, currentChapterIndex] = getChapterData(sectionData);
    const activeChapter = mainChapters[currentChapterIndex] || sectionData[sectionData.length - 1];
    const chapterChars = activeChapter?.characters ?? 0;
    const chapterStart = activeChapter?.startCharacter ?? 0;
    if (!activeChapter || chapterChars <= 0) {
      return { chapterKey: activeChapter?.reference || '', totalUnits: 0, readUnits: 0, reliable: false };
    }

    const chapterKey = `${currentBookId}:${activeChapter.reference}`;
    let totalUnits: number = chapterReadableUnitsCache.get(chapterKey) ?? 0;
    if (totalUnits <= 0) {
      let text = '';
      if (typeof document !== 'undefined') {
        const parts = sectionData.filter(
          (section) => section.reference === activeChapter.reference || section.parentChapter === activeChapter.reference
        );
        text = parts.map((part) => extractReadableText(document.getElementById(part.reference))).join(' ');
      }
      const counted = text.trim() ? countReadableUnits(text).totalEffectiveUnits : 0;
      if (counted > 0) {
        totalUnits = counted;
        chapterReadableUnitsCache.set(chapterKey, counted);
      } else {
        // Fallback before chapter DOM mounts; do not cache raw char count as exact readable units.
        totalUnits = chapterChars;
      }
    }

    const fraction = Math.min(1, Math.max(0, (explored - chapterStart) / chapterChars));
    return {
      chapterKey,
      totalUnits,
      readUnits: totalUnits * fraction,
      reliable: totalUnits > 0,
    };
  }

  function getCurrentReaderBookmarkTarget(
    sectionData: SectionWithProgress[] | undefined,
    explored: number,
    totalChars: number,
  ): {
    chapterHref: string;
    chapterTitle: string;
    progression: number | null;
    characterOffset: number;
  } {
    if (!sectionData?.length) {
      return {
        chapterHref: '',
        chapterTitle: '',
        progression: null,
        characterOffset: Math.max(0, Math.round(explored)),
      };
    }
    const [mainChapters, currentChapterIndex] = getChapterData(sectionData);
    const activeChapter = mainChapters[currentChapterIndex] || sectionData[sectionData.length - 1];
    const currentSub = sectionData.find((section) => section.progress < 100) || sectionData[sectionData.length - 1];
    const chapterHref = activeChapter?.reference || currentSub?.reference || '';
    const chapterChars = activeChapter?.characters ?? 0;
    const chapterStart = activeChapter?.startCharacter ?? 0;
    const progression = chapterChars > 0
      ? Math.min(1, Math.max(0, (explored - chapterStart) / chapterChars))
      : (totalChars > 0 ? Math.min(1, Math.max(0, explored / totalChars)) : null);
    return {
      chapterHref,
      chapterTitle: activeChapter?.label || t('Current chapter'),
      progression,
      characterOffset: Math.max(0, Math.round(explored)),
    };
  }

  function extractCurrentTtuExcerpt(chapterHref: string): string {
    const selectedText = typeof window !== 'undefined' ? window.getSelection()?.toString() : '';
    if (selectedText?.trim()) {
      return extractReadableExcerpt(selectedText, 64);
    }
    if (typeof document === 'undefined' || !chapterHref) return '';
    const chapterEl = document.getElementById(chapterHref);
    if (!chapterEl) return '';
    const text = chapterEl.textContent || '';
    return extractReadableExcerpt(text, 64);
  }

  async function toggleCurrentReaderBookmark() {
    const target = getCurrentReaderBookmarkTarget($sectionData$, exploredCharCount, bookCharCount);
    if (!target.chapterHref) return;
    setStudyNavigationCooldown();
    const res = await writeStudy(() => externalFunctions.toggleBookBookmark({
      chapterHref: target.chapterHref,
      chapterTitle: target.chapterTitle,
      label: target.chapterTitle,
      excerpt: extractCurrentTtuExcerpt(target.chapterHref),
      progression: target.progression,
      characterOffset: target.characterOffset,
      engine: 'ttsu',
    }));
    if (!res) return;
    bookBookmarks = res.bookmarks;
    showReaderToast(t(res.action === 'removed' ? 'Bookmark removed' : 'Bookmark added'));
  }

  async function deleteReaderBookmark(bm: NativeReaderBookmarkDto) {
    setStudyNavigationCooldown();
    const updated = await writeStudy(() => externalFunctions.deleteBookBookmark(bm.id));
    if (!updated) return;
    bookBookmarks = updated;
    showReaderToast(t('Bookmark deleted'));
  }

  function goToReaderBookmark(bm: NativeReaderBookmarkDto) {
    setStudyNavigationCooldown();
    showHeader = false;
    tocIsOpen$.next(false);
    const bookId = getBookIdSync();
    const targetChar = resolveBookmarkTargetCharacter(bm, $sectionData$, bookCharCount);
    const data = bookId && targetChar !== null
      ? createBookmarkDataFromCharacter(bookId, $sectionData$, targetChar)
      : undefined;
    if (!data || !bookmarkManager || targetChar === null) {
      showReaderToast(t('Unable to jump to bookmark'));
      return;
    }
    const origin = exploredCharCount;
    bookmarkManager.scrollToBookmark(data, customReadingPointScrollOffset);
    jumpReturnTarget = jumpHistory.recordJump(origin, targetChar, true);
  }

  function isPullGestureBlocked(target?: EventTarget | null): boolean {
    if (hasOverlayOrStudyUi || showHeader || showFooter) return true;
    if (typeof document !== 'undefined' && document.documentElement.dataset.komeliaImeOpen === 'true') return true;
    if (typeof window !== 'undefined' && ((window.visualViewport?.scale ?? 1) > 1.02 || Boolean(window.getSelection()?.toString().trim()))) {
      return true;
    }
    if (target instanceof Element && target.closest('[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]')) {
      return true;
    }
    return false;
  }

  function getReaderPullScrollTop(): number {
    if (typeof document === 'undefined' || typeof window === 'undefined') return 0;
    const bookEl = document.querySelector('.book-content');
    return Math.max(
      window.scrollY || 0,
      document.documentElement?.scrollTop || 0,
      document.scrollingElement?.scrollTop || 0,
      bookEl?.scrollTop || 0,
    );
  }

  function getSafeTopPx(): number {
    if (typeof document === 'undefined') return 0;
    const val = Number.parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--komelia-safe-top'));
    return Number.isFinite(val) ? val : 0;
  }

  function handlePullTouchStart(event: TouchEvent) {
    const touch = event.changedTouches[0];
    if (!touch) return;
    pullBookmarkState = pullBookmarkRecognizer.onStart({
      x: touch.clientX,
      y: touch.clientY,
      safeTop: getSafeTopPx(),
      touchCount: event.touches.length,
      scrollTop: getReaderPullScrollTop(),
      zoomScale: typeof window !== 'undefined' ? (window.visualViewport?.scale ?? 1) : 1,
      blocked: isPullGestureBlocked(event.target),
    });
  }

  function handlePullTouchMove(event: TouchEvent) {
    if (!pullBookmarkState.active) return;
    const touch = event.changedTouches[0];
    if (!touch) return;
    if (event.touches.length !== 1 || isPullGestureBlocked(null)) {
      pullBookmarkState = pullBookmarkRecognizer.onCancel();
      return;
    }
    pullBookmarkState = pullBookmarkRecognizer.onMove({
      x: touch.clientX,
      y: touch.clientY,
      blocked: false,
    });
  }

  function handlePullTouchEnd() {
    if (!pullBookmarkState.active) return;
    const {triggered} = pullBookmarkRecognizer.onEnd();
    pullBookmarkState = pullBookmarkRecognizer.getState();
    if (triggered) {
      void toggleCurrentReaderBookmark();
    }
  }

  function handlePullTouchCancel() {
    if (!pullBookmarkState.active) return;
    pullBookmarkState = pullBookmarkRecognizer.onCancel();
  }

  function showReaderMenu() {
    showHeader = true;
    showFooter = true;
  }

  function hideReaderChrome() {
    showHeader = false;
    showFooter = false;
  }

  function showReaderToast(message: string) {
    readerToastMessage = message;
    setTimeout(() => {
      if (readerToastMessage === message) {
        readerToastMessage = '';
      }
    }, READER_TOAST_DURATION_MS);
  }

  function handleDocumentPointerDown(event: PointerEvent) {
    externalFunctions.reportReaderActivity();
    hadSelectionAtPointerDown = Boolean(window.getSelection()?.toString().trim());
    if (!selectionToolbarState) {
      return;
    }

    const target = event.target;

    if (!(target instanceof Element)) {
      return;
    }

    if (target.closest('[data-komelia-study-ui], [role="toolbar"]')) {
      return;
    }

    setStudyNavigationCooldown();
    closeSelectionToolbar();
  }

  function handleReaderChromeClick(event: MouseEvent) {
    const hadSelection = hadSelectionAtPointerDown;
    hadSelectionAtPointerDown = false;
    const target = event.target;
    const isStudyTarget = target instanceof Element && Boolean(
      target.closest('[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]')
    );
    if (shouldBlockReaderNavigation({
      studyUiOpen: hasOverlayOrStudyUi,
      hasSelection: Boolean(window.getSelection()?.toString().trim()),
      hadSelectionAtGestureStart: hadSelection,
      isStudyTarget,
      suppressUntil: getStudyNavigationSuppressUntil(),
    })) {
      if (hadSelection) setStudyNavigationCooldown();
      return;
    }

    if (target instanceof Element) {
      const markEl = target.closest<HTMLElement>('[data-reader-mark-id]');
      if (markEl?.dataset.readerMarkId) {
        const hit = currentBookAnnotations.find((item) => item.id === markEl.dataset.readerMarkId);
        if (hit) {
          event.preventDefault();
          event.stopPropagation();
          setStudyNavigationCooldown();
          activeMarkPopover = {
            annotation: hit,
            rect: markEl.getBoundingClientRect(),
          };
          return;
        }
      }
    }

    if (!isReaderCenterClick(event) || isInteractiveReaderTarget(event.target)) {
      return;
    }

    if (showHeader || showFooter) {
      hideReaderChrome();
    } else {
      showReaderMenu();
    }
  }

  function isReaderCenterClick(event: MouseEvent) {
    const xRatio = event.clientX / window.innerWidth;
    const yRatio = event.clientY / window.innerHeight;

    return xRatio >= READER_CHROME_CENTER_ZONE_MIN &&
      xRatio <= READER_CHROME_CENTER_ZONE_MAX &&
      yRatio >= READER_CHROME_CENTER_ZONE_MIN &&
      yRatio <= READER_CHROME_CENTER_ZONE_MAX;
  }

  function isInteractiveReaderTarget(target: EventTarget | null) {
    if (!(target instanceof Element)) {
      return false;
    }

    return !!target.closest(
      'a, button, input, textarea, select, [role="button"], [role="dialog"], [role="toolbar"], [role="menu"], [data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [contenteditable="true"]'
    );
  }

  function closeSelectionToolbar() {
    if (selectionToolbarState || window.getSelection()?.toString().trim()) {
      setStudyNavigationCooldown();
    }
    selectionToolbarState = undefined;
    lastSelectedRange = undefined;
    lastSelectedRangeWasEmpty = true;
    clearRange(window);
  }

  function closeMarkPopover() {
    setStudyNavigationCooldown();
    activeMarkPopover = undefined;
  }

  async function handleQuickUpdateAnnotation(patch: {color?: string; style?: ReaderAnnotationStyle}) {
    if (!activeMarkPopover) return;
    setStudyNavigationCooldown();
    const nextColor = patch.color ?? activeMarkPopover.annotation.color ?? DEFAULT_READER_HIGHLIGHT_COLOR;
    const nextStyle = patch.style ?? activeMarkPopover.annotation.style ?? DEFAULT_READER_ANNOTATION_STYLE;
    activeHighlightColor = nextColor;
    activeHighlightStyle = nextStyle;
    const updated: ReaderAnnotation = {
      ...activeMarkPopover.annotation,
      color: nextColor,
      style: nextStyle,
      updatedAt: Date.now(),
    };
    if (await writeStudy(() => saveStudyAnnotation(updated)) && activeMarkPopover?.annotation.id === updated.id) {
      activeMarkPopover = {...activeMarkPopover, annotation: updated};
    }
  }

  function openNoteModalFromPopover(showCard: boolean) {
    const target = activeMarkPopover?.annotation;
    if (!target) return;
    closeMarkPopover();
    noteEditorState = {annotation: target, isNew: false, showCard};
  }

  function goToPreviousPage() {
    if (hasOverlayOrStudyUi || window.getSelection()?.toString().trim()) return;
    hideReaderChrome();
    pageManager?.prevPage();
  }

  function goToNextPage() {
    if (hasOverlayOrStudyUi || window.getSelection()?.toString().trim()) return;
    hideReaderChrome();
    pageManager?.nextPage();
  }

  function copyProgressWithFeedback(event: MouseEvent) {
    if (!$showCharacterCounter$ || !readingProgressLabel) {
      return;
    }

    copyCurrentProgress(readingProgressLabel);
    if (event.currentTarget instanceof HTMLElement) {
      pulseElement(
        event.currentTarget,
        'add',
        ACTION_FEEDBACK_OPACITY,
        ACTION_FEEDBACK_DURATION_MS
      );
    }
  }

  function goToPreviousChapter() {
    hideReaderChrome();
    changeChapter($verticalMode$ ? 1 : -1);
  }

  function goToNextChapter() {
    hideReaderChrome();
    changeChapter($verticalMode$ ? -1 : 1);
  }

  function toggleAutoScroll() {
    hideReaderChrome();
    autoScroller?.toggle();
  }

  function updateAutoScrollMultiplier(offset: number) {
    multiplier$.next(Math.max(MIN_AUTOSCROLL_MULTIPLIER, multiplier$.getValue() + offset));
  }

  function onKeydown(ev: KeyboardEvent) {
    externalFunctions.reportReaderActivity();
    if (noteEditorState) {
      if (ev.key === 'Escape' && !studyBusy) {
        ev.preventDefault();
        setStudyNavigationCooldown();
        noteEditorState = undefined;
      }
      return;
    }
    if (activeMarkPopover) {
      if (ev.key === 'Escape') {
        ev.preventDefault();
        closeMarkPopover();
      }
      return;
    }
    if (ev.defaultPrevented || dialogManager.dialogs$.getValue()[0]?.component === FootnoteDialog) return;
    if (ev.key === 'Escape') {
      setStudyNavigationCooldown();
      showHeader = false;
      showFooter = false;
      showReaderImageGallery = false;
      tocIsOpen$.next(false);
      activeSearchResultId = undefined;
      readerToastMessage = '';
      if (selectionToolbarState || window.getSelection()?.toString().trim()) {
        closeSelectionToolbar();
      }
      return;
    }

    if (
      $skipKeyDownListener$ ||
      hasOverlayOrStudyUi ||
      (ev.target instanceof HTMLElement && (ev.target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(ev.target.tagName))) ||
      ev.altKey ||
      ev.ctrlKey ||
      ev.shiftKey ||
      ev.metaKey ||
      ev.repeat
    ) {
      return;
    }

    const result = onKeydownReader(
      ev,
      bookReaderKeybindMap$.getValue(),
      bookmarkPage,
      scrollToBookmark,
      (x) => multiplier$.next(multiplier$.getValue() + x),
      autoScroller,
      pageManager,
      $verticalMode$,
      changeChapter,
      handleSetCustomReadingPoint,
      () => {
      },
      () => {
      }
    );

    if (!result) return;

    if (document.activeElement instanceof HTMLElement) {
      document.activeElement.blur();
    }
    ev.preventDefault();
  }

  function getBookIdSync() {
    let bookId: string | undefined;
    bookId$.subscribe((x) => (bookId = x)).unsubscribe();
    return bookId;
  }

  async function bookmarkPage() {
    if (!isLeaving && (noteEditorState || document.documentElement.dataset.komeliaImeOpen === 'true')) return;
    const bookId = getBookIdSync();
    if (!bookId || !bookmarkManager || !$sectionData$?.length) return;

    let currentSectionIndex = $sectionData$.findIndex((section) => section.progress < 100);
    if (currentSectionIndex == -1) {
      currentSectionIndex = $sectionData$.length - 1
    }
    let currentSection = $sectionData$[currentSectionIndex];

    let data: BookmarkData;

    showHeader = false;

    if (isPaginated) {
      const userSelectedRange = $selectionToBookmarkEnabled$
        ? getRangeForUserSelection(window, lastSelectedRange)
        : undefined;
      const bookmarkRange = userSelectedRange || customReadingPointRange;

      pulseElement(bookmarkRange?.endContainer?.parentElement, 'add', 0.5, 500);

      data = bookmarkManager.formatBookmarkDataByRange(bookId, currentSectionIndex, currentSection.reference, bookmarkRange);

      if (userSelectedRange) {
        clearRange(window);
      }
    } else {
      data = bookmarkManager.formatBookmarkData(bookId, currentSectionIndex, currentSection.reference, customReadingPointScrollOffset);
    }

    // Keep a slower earlier bookmark from overwriting the exit position.
    const save = (): Promise<undefined> => externalFunctions.putBookmark(data);
    const write = previousBookmarkWrite.then(save, save);
    previousBookmarkWrite = write;
    await write;

    bookmarkData = Promise.resolve(data);
  }

  async function scrollToBookmark() {
    const data = await bookmarkData;
    if (!data || !bookmarkManager) return;

    const targetChar = data.exploredCharCount ?? 0;
    const origin = exploredCharCount;
    bookmarkManager.scrollToBookmark(data, customReadingPointScrollOffset);
    jumpReturnTarget = jumpHistory.recordJump(origin, targetChar, true);
  }

  function returnToJumpOrigin() {
    setStudyNavigationCooldown();
    const target = jumpHistory.consumeReturn();
    jumpReturnTarget = null;
    if (target === null) return;
    skipNextJumpObservation = true;
    scrollToCharacter(target);
  }

  function dismissJumpReturn() {
    setStudyNavigationCooldown();
    jumpHistory.dismiss();
    jumpReturnTarget = null;
  }

  function scrollToCharacter(startCharacter: number, recordJump = false) {
    const bookId = getBookIdSync();
    const data = bookId
      ? createBookmarkDataFromCharacter(bookId, $sectionData$, startCharacter)
      : undefined;

    if (!data || !bookmarkManager) {
      return;
    }

    const origin = exploredCharCount;
    bookmarkManager.scrollToBookmark(data, customReadingPointScrollOffset);
    if (recordJump) {
      jumpReturnTarget = jumpHistory.recordJump(origin, startCharacter, true);
    }
  }

  function handleSearchResultClick(result: ReaderSearchResult) {
    setStudyNavigationCooldown();
    activeSearchResultId = result.id;
    showHeader = false;
    tocIsOpen$.next(false);
    const chapter = readerSearchIndex.find(item => item.chapterReference === result.chapterReference);
    if (chapter) {
      const targetChar = chapter.startCharacter + readingOffset(chapter, result.startCharacter - chapter.startCharacter);
      scrollToCharacter(targetChar, true);
    }
  }

  function activateRelativeSearchResult(offset: number) {
    if (!searchResults.length) {
      return;
    }

    const currentIndex = Math.max(
      0,
      searchResults.findIndex((result) => result.id === activeSearchResultId)
    );
    const nextIndex = (currentIndex + offset + searchResults.length) % searchResults.length;

    handleSearchResultClick(searchResults[nextIndex]);
  }

  function handleAnnotationClick(annotation: ReaderAnnotation) {
    setStudyNavigationCooldown();
    showHeader = false;
    tocIsOpen$.next(false);
    const section = $sectionData$?.find(item =>
      normalizeChapterHref(item.reference) === normalizeChapterHref(annotation.chapterReference)
    );
    if (!section) {
      showReaderToast(t('Unable to jump to bookmark'));
      return;
    }
    const start = section.startCharacter || 0;
    scrollToCharacter(start + chapterTextOffset(annotation, start), true);
  }

  async function handleAnnotationDelete(annotation: ReaderAnnotation) {
    setStudyNavigationCooldown();
    if (!await writeStudy(() => deleteStudyAnnotation(annotation.bookId || currentBookId, annotation.id))) return;
    if (activeMarkPopover?.annotation.id === annotation.id) {
      activeMarkPopover = undefined;
    }
    if (noteEditorState?.annotation.id === annotation.id) {
      noteEditorState = undefined;
    }
    showReaderToast(t('Highlight deleted'));
  }

  async function highlightSelection() {
    setStudyNavigationCooldown();
    const annotation = createAnnotationFromRange(
      window,
      lastSelectedRange,
      $sectionData$,
      currentBookId,
      activeHighlightColor,
      activeHighlightStyle,
      '',
      activeChapterLabel
    );

    if (!annotation) {
      showReaderToast(t('Current selection cannot be highlighted'));
      closeSelectionToolbar();
      return;
    }

    if (!await writeStudy(() => saveStudyAnnotation(annotation))) return;
    closeSelectionToolbar();
    showReaderToast(t('Highlighted'));
  }

  function openSelectionNoteModal(showCard = false) {
    setStudyNavigationCooldown();
    const annotation = createAnnotationFromRange(
      window,
      lastSelectedRange,
      $sectionData$,
      currentBookId,
      activeHighlightColor,
      activeHighlightStyle,
      '',
      activeChapterLabel
    );
    if (!annotation) {
      showReaderToast(t('Current selection cannot be highlighted'));
      closeSelectionToolbar();
      return;
    }
    closeSelectionToolbar();
    noteEditorState = {annotation, isNew: true, showCard};
  }

  async function handleSaveNoteModal(patch: {noteText: string; color: string; style: ReaderAnnotationStyle}) {
    if (!noteEditorState) return;
    setStudyNavigationCooldown();
    const updated: ReaderAnnotation = {
      ...noteEditorState.annotation,
      noteText: patch.noteText,
      color: patch.color,
      style: patch.style,
      updatedAt: Date.now(),
    };
    activeHighlightColor = patch.color;
    activeHighlightStyle = patch.style;
    const editor = noteEditorState;
    if (!await writeStudy(() => saveStudyAnnotation(updated)) || noteEditorState !== editor) return;
    noteEditorState = undefined;
    showReaderToast(t('Note saved'));
  }

  async function handleExportMarkdown() {
    const result = await exportStudyAnnotationsMarkdown($rawBookData$?.title || '');
    showReaderToast(t('Exported {count} notes', {count: result.count}));
  }

  async function copyTextFeedback(text: string) {
    try {
      await externalFunctions.copyReaderText(text);
      showReaderToast(t('Copied'));
    } catch {
      showReaderToast(t('Copy failed'));
    }
  }

  async function handleShareQuoteCard(dataUrl: string, fileName: string) {
    const result = await externalFunctions.shareReaderImage(dataUrl, fileName);
    if (result === 'shared') showReaderToast(t('Share opened'));
    else if (result === 'saved') showReaderToast(t('Image saved'));
    else if (result === 'failed') showReaderToast(t('Share failed'));
  }

  async function handleSaveQuoteCard(dataUrl: string, fileName: string) {
    if (savingQuoteCard) return;
    if (!dataUrl) {
      showReaderToast(t('Save failed'));
      return;
    }
    savingQuoteCard = true;
    try {
      const saved = await externalFunctions.saveReaderImage(dataUrl, fileName);
      if (saved) showReaderToast(t('Image saved'));
    } catch {
      showReaderToast(t('Save failed'));
    } finally {
      savingQuoteCard = false;
    }
  }

  async function bookmarkSelection() {
    await bookmarkPage();
    closeSelectionToolbar();
  }

  async function copySelectionText() {
    if (!selectionToolbarState?.text) {
      return;
    }

    try {
      await navigator.clipboard.writeText(selectionToolbarState.text);
      showReaderToast(t('Copied'));
    } catch (error: any) {
      logger.error(`Error writing selected text to Clipboard: ${error.message}`);
      showReaderToast(t('Copy failed'));
    } finally {
      closeSelectionToolbar();
    }
  }

  async function searchSelectionOnWeb() {
    if (!selectionToolbarState?.text) {
      return;
    }

    const selectedText = selectionToolbarState.text;
    const openedWindow = window.open(
      `https://www.google.com/search?q=${encodeURIComponent(selectedText)}`,
      '_blank',
      'noopener,noreferrer'
    );

    if (!openedWindow) {
      try {
        await navigator.clipboard.writeText(selectedText);
        showReaderToast(t('Browser blocked the search, text copied'));
      } catch (error: any) {
        logger.error(`Error copying selected text after blocked web search: ${error.message}`);
        showReaderToast(t('Browser blocked the search'));
      }
    }

    closeSelectionToolbar();
  }

  async function onFullscreenClick() {
    showHeader = false;

    if (await externalFunctions.isFullscreen()) {
      await externalFunctions.exitFullscreen()
    } else {
      await externalFunctions.enterFullscreen()
    }
  }

  function changeChapter(offset: number) {
    if (!$sectionData$?.length) {
      return;
    }

    const [mainChapters, currentChapterIndex] = getChapterData($sectionData$);

    if (
      (!currentChapterIndex && offset === -1) ||
      (offset === 1 && currentChapterIndex === mainChapters.length - 1)
    ) {
      return;
    }

    const nextChapter = mainChapters[currentChapterIndex + offset];

    if (!nextChapter) {
      return;
    }

    nextChapter$.next(nextChapter.reference);
  }

  function openActionBackdrop() {
    dialogManager.dialogs$.next([
      {
        component: '<div/>',
        disableCloseOnClick: true
      }
    ]);
  }

  let isLeaving = false;

  function showCloseError(error: unknown) {
    logger.error(nativeExitErrorMessage(error, t('Error')));
    dialogManager.dialogs$.next([
      {
        component: MessageDialog,
        props: {
          title: t('Error'),
          message: t('Could not close the book. Try again.'),
          onRetry: () => { void closeReaderWithoutSaving(); }
        },
        disableCloseOnClick: true
      }
    ]);
  }

  async function closeReaderWithoutSaving() {
    if (isLeaving) return;
    isLeaving = true;
    dialogManager.dialogs$.next([]);
    try {
      await externalFunctions.closeBook();
    } catch (error: unknown) {
      showCloseError(error);
    } finally {
      isLeaving = false;
    }
  }

  async function leaveReader() {
    if (studyBusy) return;
    if (noteEditorState) {
      setStudyNavigationCooldown();
      noteEditorState = undefined;
      return;
    }
    if (activeMarkPopover) {
      closeMarkPopover();
      return;
    }
    if (selectionToolbarState || window.getSelection()?.toString().trim()) {
      closeSelectionToolbar();
      return;
    }
    if (settingsOpen && onCloseSettings) {
      onCloseSettings();
      return;
    }
    if ($tocIsOpen$) {
      setStudyNavigationCooldown();
      tocIsOpen$.next(false);
      return;
    }
    if (showReaderImageGallery) {
      setStudyNavigationCooldown();
      showReaderImageGallery = false;
      return;
    }
    if (!isLeaving && dialogManager.dialogs$.getValue().length > 0) {
      setStudyNavigationCooldown();
      dialogManager.dialogs$.next([]);
      return;
    }
    if (isLeaving) return;
    isLeaving = true;
    let savingPosition = false;
    try {
      await tick();

      autoScroller?.off();

      if ($confirmClose$ && storedExploredCharacter !== exploredCharCount) {
        const wasCanceled = await new Promise((resolver) => {
          dialogManager.dialogs$.next([
            {
              component: ConfirmDialog,
              props: {
                dialogHeader: t('Confirm Exit'),
                dialogMessage: t('Your current location was not bookmarked. Continue leaving?'),
                resolver
              },

              disableCloseOnClick: true
            }
          ]);
        });

        if (wasCanceled) {
          return;
        }

        await tick();
      }

      openActionBackdrop();

      if (!$manualBookmark$) {
        savingPosition = true;
        await bookmarkPage();
        savingPosition = false;
      }

      dialogManager.dialogs$.next([]);
      await externalFunctions.closeBook();
    } catch (error: unknown) {
      if (!savingPosition) {
        showCloseError(error);
        return;
      }
      logger.error(nativeExitErrorMessage(error, t('Error')));
      dialogManager.dialogs$.next([
        {
          component: MessageDialog,
          props: {
            title: t('Error'),
            message: t('Could not save your reading position. Try again.'),
            onRetry: () => {
              dialogManager.dialogs$.next([]);
              void leaveReader();
            },
            onExitWithoutSaving: () => {
              void closeReaderWithoutSaving();
            }
          },
          disableCloseOnClick: true
        }
      ]);
    } finally {
      isLeaving = false;
    }
  }

  function handleSetCustomReadingPoint() {
    if (!$customReadingPointEnabled$ && !isPaginated) {
      return;
    }

    const contentEl = document.querySelector('.book-content');

    if (!contentEl) {
      return;
    }

    autoScroller?.off();

    if (isPaginated) {
      customReadingPointTop = window.innerHeight / 2 - 2;
      customReadingPointLeft = window.innerWidth / 2 - 2;
    }

    showHeader = false;
    isSelectingCustomReadingPoint = true;
    document.body.classList.add('cursor-crosshair');

    const {
      elLeftReferencePoint,
      elTopReferencePoint,
      elRightReferencePoint,
      elBottomReferencePoint,
      pointGap
    } = getReferencePoints(window, contentEl, $verticalMode$, $firstDimensionMargin$);

    merge(fromEvent(document, 'pointerup'), fromEvent(document, 'pointermove'))
      // eslint-disable-next-line rxjs/no-ignored-takewhile-value
      .pipe(takeWhile(() => isSelectingCustomReadingPoint))
      .subscribe((event: Event) => {
        if (!(event instanceof PointerEvent)) {
          return;
        }

        if (event.type === 'pointerup') {
          document.body.classList.remove('cursor-crosshair');
          isSelectingCustomReadingPoint = false;

          tick().then(() => {
            customReadingPointLeft = $verticalMode$ ? event.x : customReadingPointLeft;
            customReadingPointTop = $verticalMode$ ? customReadingPointTop : event.y;

            const result = getParagraphToPoint(customReadingPointLeft, customReadingPointTop);

            if (result) {
              pulseElement(result.parent, 'add', 0.5, 500);
            }

            if (isPaginated) {
              customReadingPointRange = result?.range;
            } else {
              let newPercentage = 0;

              if ($verticalMode$) {
                newPercentage = Math.ceil(
                  (Math.max(0, customReadingPointLeft - elLeftReferencePoint) /
                    (elRightReferencePoint - elLeftReferencePoint)) *
                  100
                );

                verticalCustomReadingPosition$.next(newPercentage);
              } else {
                newPercentage = Math.ceil(
                  (Math.max(0, customReadingPointTop - elTopReferencePoint) /
                    (elBottomReferencePoint - elTopReferencePoint)) *
                  100
                );

                horizontalCustomReadingPosition$.next(newPercentage);
              }

              customReadingPoint = newPercentage;
            }

          });
        } else {
          const insideXBound =
            event.x >= elLeftReferencePoint + pointGap && event.x <= elRightReferencePoint;
          const insideYBound =
            event.y >= elTopReferencePoint && event.y <= elBottomReferencePoint - pointGap;

          if (isPaginated) {
            customReadingPointTop = insideYBound ? event.y : customReadingPointTop;
            customReadingPointLeft = insideXBound ? event.x : customReadingPointLeft;
          } else if ($verticalMode$ && insideXBound) {
            customReadingPointLeft = event.x;
          } else if (!$verticalMode$ && insideYBound) {
            customReadingPointTop = event.y;
          }
        }
      });
  }

  function openToc() {
    if (!$sectionData$?.length) {
      showHeader = true;
      return;
    }

    showHeader = false;
    tocIsOpen$.next(true);
  }


</script>

{$setBackgroundColor$ ?? ''}
{#await initPromise}
  <div class="fixed inset-0 flex h-full w-full items-center justify-center text-7xl">
    <Fa icon={faSpinner} spin/>
  </div>
{:then _}
  {$collectReaderImageGallerySpoilerToggles$ ?? ''}
  {$handleUpdateImageGalleryPictureSpoilers$ ?? ''}
  <ReaderChrome
      {showHeader}
      showImageGallery={showReaderImageGallery}
      navigationOpen={!!$tocIsOpen$}
      studyUiOpen={Boolean(selectionToolbarState || activeMarkPopover || noteEditorState)}
      hasBookData={!!$bookData$}
      hasChapterData={!!$sectionData$?.length}
      hasPageManager={!!pageManager}
      {showFooter}
      {bookCharCount}
      showCharacterCounter={$showCharacterCounter$}
      {readingProgressPercent}
      {readingProgressLabel}
      {activeChapterLabel}
      paperColor={$backgroundColor$}
      inkColor={$themeOption$?.fontColor}
      tooltipColor={$themeOption$?.tooltipTextFontColor}
      viewMode={$viewMode$}
      autoScrollMultiplier={$multiplier$}
      autoScrollEnabled={isAutoScrollerEnabled}
      onOpenNavigation={openToc}
      onPreviousPage={goToPreviousPage}
      onNextPage={goToNextPage}
      onPreviousChapter={goToPreviousChapter}
      onNextChapter={goToNextChapter}
      onCopyProgress={copyProgressWithFeedback}
      onToggleAutoScroll={toggleAutoScroll}
      onAutoScrollMultiplierChange={updateAutoScrollMultiplier}
      isCurrentBookmarked={Boolean(currentMatchingBookmark)}
      onToggleBookmark={() => void toggleCurrentReaderBookmark()}
  />
  {#if showHeader}
    <!-- svelte-ignore a11y_no_static_element_interactions -->
    <!-- svelte-ignore a11y_click_events_have_key_events -->
    <div
        class="writing-horizontal-tb fixed inset-x-0 top-0 z-10 w-full"
        data-komelia-chrome-motion
        data-komelia-study-ui
        style:--komelia-reader-paper={$backgroundColor$}
        style:--komelia-reader-ink={$themeOption$?.fontColor}
        transition:fly|local={{ y: -24, duration: prefersReducedChromeMotion() ? 0 : 220, easing: quintInOut }}
        use:clickOutside={() => (showHeader = false)}
        onpointerdown={(event) => event.stopPropagation()}
        ontouchstart={(event) => event.stopPropagation()}
        ontouchend={(event) => event.stopPropagation()}
        onclick={(event) => event.stopPropagation()}
    >
      <BookReaderHeader
          title={$rawBookData$?.title ?? t('Loading')}
          chapterTitle={activeChapterLabel}
          hasChapterData={!!$sectionData$?.length}
          hasCustomReadingPoint={!!(
            ($customReadingPointEnabled$ || isPaginated) &&
            ((isPaginated && customReadingPointRange) ||
            (!isPaginated && customReadingPointLeft > -1 && customReadingPointTop > -1))
            )}
          showFullscreenButton={fullscreenAvailable}
          autoScrollMultiplier={$multiplier$}
          {hasBookmarkData}
          tocClick={openToc}
          completeBook={completeBook}
          setCustomReadingPoint={handleSetCustomReadingPoint}
          showCustomReadingPoint={() => {
            showHeader = false;
            showCustomReadingPoint = true;
        }}
          resetCustomReadingPoint={() => {
            showHeader = false;
            if (isPaginated) {
              customReadingPointRange = undefined;
            } else if ($verticalMode$) {
              verticalCustomReadingPosition$.next(100);
              customReadingPoint = 100;
            } else {
              horizontalCustomReadingPosition$.next(0);
              customReadingPoint = 0;
            }
        }}
          fullscreenClick={onFullscreenClick}
          bookmarkClick={bookmarkPage}
          scrollToBookmarkClick={() => {
            showHeader = false;
            scrollToBookmark();
          }}
          readerImageGalleryClick={() => {
            showHeader = false;
            showReaderImageGallery = true;
            }}
          settingsClick={onSettingsClick}
          closeBook={leaveReader}
          bind:isBookmarkScreen
      />
    </div>
  {/if}
  {#if $bookData$ && $rawBookData$}
    <StyleSheetRenderer styleSheet={$bookData$.styleSheet}/>
    <BookReader
        htmlContent={$bookData$.htmlContent}
        width={$containerViewportWidth$ ?? 0}
        height={$containerViewportHeight$ ?? 0}
        verticalMode={$verticalMode$}
        fontColor={$themeOption$?.fontColor}
        backgroundColor={$backgroundColor$}
        hintFuriganaFontColor={$themeOption$?.hintFuriganaFontColor}
        hintFuriganaShadowColor={$themeOption$?.hintFuriganaShadowColor}
        fontFamilyGroupOne={$serifFontFamily$}
        fontFamilyGroupTwo={$sansFontFamily$}
        fontSize={$fontSize$}
        lineHeight={$lineHeight$}
        hideSpoilerImage={$hideSpoilerImage$}
        hideFurigana={$hideFurigana$}
        furiganaStyle={$furiganaStyle$}
        viewMode={$viewMode$}
        secondDimensionMaxValue={$secondDimensionMaxValue$}
        firstDimensionMargin={$firstDimensionMargin$}
        autoPositionOnResize={$autoPositionOnResize$}
        avoidPageBreak={$avoidPageBreak$}
        pageColumns={$pageColumns$}
        autoBookmark={$autoBookmark$}
        autoBookmarkTime={$autoBookmarkTime$}
        multiplier={$multiplier$}
        bind:exploredCharCount
        bind:bookCharCount
        bind:isBookmarkScreen
        bind:bookmarkData
        bind:autoScroller
        bind:bookmarkManager
        bind:pageManager
        bind:customReadingPoint
        bind:customReadingPointTop
        bind:customReadingPointLeft
        bind:customReadingPointScrollOffset
        bind:customReadingPointRange
        bind:showCustomReadingPoint
        on:bookmark={bookmarkPage}
    />
    <ReaderAnnotationLayer
        annotations={currentBookAnnotations}
        activeSearchResult={activeSearchResult}
        sectionData={$rawBookData$.sections}
        htmlContent={$bookData$.htmlContent}
        {isPaginated}
        chineseConversion={$typographyState$.chineseConversion}
        focusAnnotationId={pendingInitialAnnotationId}
        onFocusAnnotationHandled={() => {
          pendingInitialAnnotationId = null;
        }}
    />
    {$initBookmarkData$ ?? ''}
    {$setWritingMode$ ?? ''}
    {$textSelector$ ?? ''}
  {/if}

  {#if $viewMode$ === ViewMode.Continuous && $backgroundColor$}
    <div
        class="komelia-safe-veil komelia-safe-veil-top writing-horizontal-tb pointer-events-none fixed inset-x-0 top-0 z-[4]"
        class:has-micro={$immersionState$.statusBarEnabled && !showHeader && !$tocIsOpen$ && bookCharCount > 0}
        style:--komelia-reader-paper={$backgroundColor$}
        aria-hidden="true"
    ></div>
    <div
        class="komelia-safe-veil komelia-safe-veil-bottom writing-horizontal-tb pointer-events-none fixed inset-x-0 bottom-0 z-[4]"
        class:has-micro={$immersionState$.statusBarEnabled && !showFooter && !$tocIsOpen$ && bookCharCount > 0}
        style:--komelia-reader-paper={$backgroundColor$}
        aria-hidden="true"
    ></div>
  {/if}

  {#if $immersionState$.statusBarEnabled && !showHeader && !showFooter && !$tocIsOpen$ && bookCharCount > 0}
    {@const microTitle = activeChapterLabel || $rawBookData$?.title || ''}
    {@const microBattery = $deviceStatus$.batteryPercent !== null
      ? `${$deviceStatus$.isCharging ? '⚡' : ''}${$deviceStatus$.batteryPercent}%`
      : ''}
    {@const microMeta = [$deviceStatus$.timeText, microBattery].filter(Boolean).join(' · ')}
    <div
        class="komelia-micro-status writing-horizontal-tb pointer-events-none fixed inset-x-0 inset-y-0 z-[5] select-none"
        style:--komelia-reader-paper={$backgroundColor$}
        style:--komelia-reader-ink={$themeOption$?.fontColor}
        aria-hidden="true"
    >
      {#if microTitle}
        <div class="komelia-micro-top">
          <span class="komelia-micro-pill truncate">{microTitle}</span>
        </div>
      {/if}
      <div class="komelia-micro-bottom">
        <span class="komelia-micro-pill">{readingProgressPercent.toFixed(1)}% · {chapterRemainingLabel} · {exploredCharCount} / {bookCharCount}</span>
        {#if microMeta}
          <span class="komelia-micro-pill">{microMeta}</span>
        {/if}
      </div>
    </div>
  {/if}

  {#if jumpReturnTarget !== null && !$tocIsOpen$}
    <!-- svelte-ignore a11y_no_static_element_interactions -->
    <!-- svelte-ignore a11y_click_events_have_key_events -->
    <div
        data-komelia-study-ui
        class="komelia-jump-return-wrap writing-horizontal-tb fixed left-1/2 z-[45] -translate-x-1/2"
        style:bottom={showFooter ? '82px' : '38px'}
        onpointerdown={(event) => event.stopPropagation()}
        ontouchstart={(event) => event.stopPropagation()}
        ontouchmove={(event) => event.stopPropagation()}
        ontouchend={(event) => event.stopPropagation()}
        onclick={(event) => event.stopPropagation()}
    >
      <div class="komelia-jump-return-pill">
        <button
            type="button"
            class="komelia-jump-return-btn"
            onclick={returnToJumpOrigin}
        >
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M9 14L4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/>
          </svg>
          <span>{t('Return to previous position')}</span>
        </button>
        <button
            type="button"
            class="komelia-jump-dismiss-btn"
            aria-label={t('Dismiss return pill')}
            onclick={dismissJumpReturn}
        >
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true">
            <path d="M18 6L6 18M6 6l12 12"/>
          </svg>
        </button>
      </div>
    </div>
  {/if}

  {#if selectionToolbarState && !activeMarkPopover && !noteEditorState}
    <SelectionActionToolbar
        selection={selectionToolbarState}
        selectedColor={activeHighlightColor}
        selectedStyle={activeHighlightStyle}
        onSelectColor={(color) => (activeHighlightColor = color)}
        onSelectStyle={(style) => (activeHighlightStyle = style)}
        onHighlight={highlightSelection}
        onWriteNote={() => openSelectionNoteModal(false)}
        onQuoteCard={() => openSelectionNoteModal(true)}
        onBookmark={bookmarkSelection}
        onCopy={copySelectionText}
        onCancel={closeSelectionToolbar}
    />
  {/if}

  {#if activeMarkPopover && !noteEditorState}
    <HighlightActionPopover
        annotation={activeMarkPopover.annotation}
        anchorRect={activeMarkPopover.rect}
        {cardTheme}
        onQuickUpdate={handleQuickUpdateAnnotation}
        onWriteNote={() => openNoteModalFromPopover(false)}
        onQuoteCard={() => openNoteModalFromPopover(true)}
        onCopy={() => {
          const text = activeMarkPopover?.annotation.text;
          closeMarkPopover();
          if (text) void copyTextFeedback(text);
        }}
        onDelete={() => {
          const target = activeMarkPopover?.annotation;
          closeMarkPopover();
          if (target) handleAnnotationDelete(target);
        }}
        onClose={closeMarkPopover}
    />
  {/if}

  {#if noteEditorState}
    <AnnotationNoteModal
        annotation={noteEditorState.annotation}
        isNew={noteEditorState.isNew}
        bookTitle={$rawBookData$?.title ?? ''}
        {cardTheme}
        initialShowCard={noteEditorState.showCard}
        busy={studyBusy}
        onSave={handleSaveNoteModal}
        onDelete={noteEditorState.isNew ? undefined : () => noteEditorState && handleAnnotationDelete(noteEditorState.annotation)}
        onCopyQuote={(text) => void copyTextFeedback(text)}
        onShareImage={(dataUrl, fileName) => void handleShareQuoteCard(dataUrl, fileName)}
        onSaveImage={(dataUrl, fileName) => void handleSaveQuoteCard(dataUrl, fileName)}
        onClose={() => {
          if (studyBusy) return;
          setStudyNavigationCooldown();
          noteEditorState = undefined;
        }}
    />
  {/if}

  {#if pullBookmarkState.active && !$tocIsOpen$}
    <div
        class="komelia-pull-bookmark-pill writing-horizontal-tb fixed left-1/2 z-[46] -translate-x-1/2 rounded-full px-3.5 py-1.5 text-xs font-medium shadow-lg backdrop-blur-md"
        class:is-armed={pullBookmarkState.armed}
        class:is-reduced-motion={prefersReducedChromeMotion()}
        style:top={`calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + ${Math.round(Math.min(36, 12 + pullBookmarkState.deltaY * 0.25))}px)`}
        aria-live="polite"
    >
      {#if pullBookmarkState.armed}
        {t(currentMatchingBookmark ? 'Release to remove bookmark' : 'Release to add bookmark')}
      {:else}
        {t('Pull down to add bookmark')}
      {/if}
    </div>
  {/if}

  {#if readerToastMessage}
    <div
        class="komelia-reader-toast rounded-full px-4 py-2 text-sm font-medium shadow-xl shadow-black/25 backdrop-blur-md"
        role="status"
        aria-live="polite"
    >
      {readerToastMessage}
    </div>
  {/if}

  {#if $sectionData$ && $tocIsOpen$ }
    <div use:clickOutside={() => { setStudyNavigationCooldown(); tocIsOpen$.next(false); }}>
      <ReaderNavigationDrawer
          bookTitle={$rawBookData$?.title ?? ''}
          toc={$rawBookData$?.toc}
          sectionData={$sectionData$}
          verticalMode={$verticalMode$}
          {exploredCharCount}
          fontColor={$themeOption$?.fontColor}
          backgroundColor={$backgroundColor$}
          searchQuery={rawSearchQuery}
          {searchResults}
          {activeSearchResultId}
          annotations={currentBookAnnotations}
          bookmarks={bookBookmarks}
          isCurrentBookmarked={Boolean(currentMatchingBookmark)}
          onToggleCurrentBookmark={() => void toggleCurrentReaderBookmark()}
          onBookmarkClick={goToReaderBookmark}
          onBookmarkDelete={(bm) => void deleteReaderBookmark(bm)}
          onClose={() => {
            setStudyNavigationCooldown();
            tocIsOpen$.next(false);
          }}
          onSearchQueryInput={(query) => (rawSearchQuery = query)}
          onPreviousSearchResult={() => activateRelativeSearchResult(-1)}
          onNextSearchResult={() => activateRelativeSearchResult(1)}
          onSearchResultClick={handleSearchResultClick}
          onAnnotationClick={handleAnnotationClick}
          onAnnotationEdit={(annotation) => {
            setStudyNavigationCooldown();
            tocIsOpen$.next(false);
            noteEditorState = {annotation, isNew: false, showCard: false};
          }}
          onAnnotationDelete={handleAnnotationDelete}
          onExportMarkdown={() => void handleExportMarkdown()}
      />
    </div>
  {/if}

  {#if showReaderImageGallery}
    <BookReaderImageGallery
        fontColor={$themeOption$.fontColor}
        backgroundColor={$backgroundColor$}
        on:close={() => {
          setStudyNavigationCooldown();
          showReaderImageGallery = false;
        }}
    />
  {/if}

  {#if (isSelectingCustomReadingPoint && !$isMobile$) || (!isPaginated && showCustomReadingPoint)}
    <div
        class="fixed left-0 z-20 h-[1px] w-full border border-red-500"
        style:top={`${customReadingPointTop}px`}
    ></div>
    <div
        class="fixed top-0 z-20 h-full w-[1px] border border-red-500"
        style:left={`${customReadingPointLeft}px`}
    ></div>
  {/if}

{/await}

<svelte:window
    on:keydown={onKeydown}
    on:click={handleReaderChromeClick}
    on:wheel|passive={() => externalFunctions.reportReaderActivity()}
    on:beforeunload={handleUnload}
    on:resize={() => {
  }}
/>

<style>
  .komelia-safe-veil-top {
    height: var(--komelia-safe-top, env(safe-area-inset-top, 0px));
    background: var(--komelia-reader-paper, transparent);
  }
  .komelia-safe-veil-top.has-micro {
    height: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 28px);
    background: linear-gradient(
      to bottom,
      var(--komelia-reader-paper, transparent) calc(100% - 8px),
      transparent
    );
  }
  .komelia-safe-veil-bottom {
    height: var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px));
    background: var(--komelia-reader-paper, transparent);
  }
  .komelia-safe-veil-bottom.has-micro {
    height: calc(var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px)) + 28px);
    background: linear-gradient(
      to top,
      var(--komelia-reader-paper, transparent) calc(100% - 8px),
      transparent
    );
  }
  .komelia-micro-status {
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    padding: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 4px) 14px calc(var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px)) + 6px);
    font-size: 11px;
    line-height: 1.25;
    font-variant-numeric: tabular-nums;
    color: var(--komelia-reader-ink, inherit);
  }
  .komelia-micro-top {
    display: flex;
    justify-content: flex-start;
    max-width: 78vw;
  }
  .komelia-micro-bottom {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }
  .komelia-micro-pill {
    display: inline-block;
    max-width: 100%;
    padding: 2px 8px;
    border-radius: 999px;
    opacity: 0.86;
    background: color-mix(in srgb, var(--komelia-reader-paper, #141920) 88%, transparent);
    backdrop-filter: blur(6px);
  }
  .komelia-jump-return-pill {
    display: inline-flex;
    align-items: center;
    border-radius: 999px;
    background: rgba(18, 22, 29, 0.86);
    color: #f4f7fb;
    border: 1px solid rgba(255, 255, 255, 0.16);
    box-shadow: 0 10px 26px rgba(0, 0, 0, 0.28);
    backdrop-filter: blur(14px);
    -webkit-backdrop-filter: blur(14px);
  }
  .komelia-jump-return-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 8px 8px 8px 14px;
    font-size: 13px;
    font-weight: 500;
    background: transparent;
    border: 0;
    color: inherit;
    cursor: pointer;
    white-space: nowrap;
  }
  .komelia-jump-dismiss-btn {
    display: inline-grid;
    place-items: center;
    width: 34px;
    height: 34px;
    border: 0;
    background: transparent;
    color: rgba(244, 247, 251, 0.72);
    cursor: pointer;
    border-radius: 999px;
  }
  .komelia-reader-toast {
    position: fixed;
    left: 50%;
    transform: translateX(-50%);
    top: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 16px);
    z-index: 2600;
    background: rgba(15, 23, 42, 0.92);
    color: #f8fafc;
    max-width: calc(100vw - 32px);
    text-align: center;
    writing-mode: horizontal-tb;
    pointer-events: none;
  }
  .komelia-pull-bookmark-pill {
    background: rgba(15, 23, 42, 0.86);
    color: #f8fafc;
    border: 1px solid rgba(255, 255, 255, 0.14);
    pointer-events: none;
    transition: transform 120ms ease-out, background-color 120ms ease-out;
  }
  .komelia-pull-bookmark-pill.is-armed {
    background: rgba(29, 78, 216, 0.92);
    border-color: rgba(147, 197, 253, 0.55);
  }
  .komelia-pull-bookmark-pill.is-reduced-motion {
    transition: none;
  }
</style>

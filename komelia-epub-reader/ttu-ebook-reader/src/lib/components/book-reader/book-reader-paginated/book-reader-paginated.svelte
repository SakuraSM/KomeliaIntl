<script lang="ts">
  import {nextChapter$} from '$lib/components/book-reader/book-toc/book-toc';
  import HtmlRenderer from '$lib/components/html-renderer.svelte';
  import type {BookmarkData} from '$lib/data/books-db';
  import {SECTION_CHANGE} from '$lib/data/events';
  import {FuriganaStyle} from '$lib/data/furigana-style';
  import {logger} from '$lib/data/logger';
  import {
    disableWheelNavigation$,
    firstDimensionMargin$,
    selectionToBookmarkEnabled$,
    skipKeyDownListener$,
    swipeThreshold$,
    userFonts$
  } from '$lib/data/store';
  import {clearRange, createRange, pulseElement} from '$lib/functions/range-util';
  import {getExternalTargetElement, isMobile$} from '$lib/functions/utils';
  import {faBookmark, faSpinner} from '@fortawesome/free-solid-svg-icons';
  import {
    BehaviorSubject,
    combineLatest,
    debounceTime,
    distinctUntilChanged,
    filter,
    fromEvent,
    map,
    skip,
    Subject,
    type Subscription,
    switchMap,
    take,
    takeUntil,
    throttleTime
  } from 'rxjs';
  import Fa from 'svelte-fa';
  import {swipe, type SwipePointerEventDetail} from 'svelte-gestures';
  import type {BookmarkManager, PageManager} from '../types';
  import {getParagraphNodes} from '../get-paragraph-nodes';
  import {BookmarkManagerPaginated} from './bookmark-manager-paginated';
  import {PageManagerPaginated} from './page-manager-paginated';
  import {SectionCharacterStatsCalculator} from './section-character-stats-calculator';
  import {createEventDispatcher, onDestroy, onMount} from 'svelte';
  import type {Font} from "$lib/data/fonts";
  import {immersionState$} from '$lib/data/immersion';
  import {getStudyNavigationSuppressUntil, shouldBlockReaderNavigation} from '../../../../../../shared/annotation-utils.mjs';

  export let htmlContent: string;

  export let width: number;

  export let height: number;

  export let verticalMode: boolean;

  export let fontColor: string;

  export let backgroundColor: string;

  export let hintFuriganaFontColor: string;

  export let hintFuriganaShadowColor: string;

  export let fontFamilyGroupOne: Font;

  export let fontFamilyGroupTwo: Font;

  export let fontSize: number;

  export let lineHeight: number;

  export let hideSpoilerImage: boolean;

  export let hideFurigana: boolean;

  export let furiganaStyle: FuriganaStyle;


  export let bookmarkData: Promise<BookmarkData | undefined>;

  export let pageManager: PageManager | undefined;

  export let bookmarkManager: BookmarkManager | undefined;

  export let exploredCharCount: number;

  export let bookCharCount: number;

  export let isBookmarkScreen = false;

  export let avoidPageBreak = true;

  export let pageColumns: number;

  export let firstDimensionMargin: number;

  export let autoBookmark = false;

  export let autoBookmarkTime: number;

  export let customReadingPointRange: Range | undefined;

  export let showCustomReadingPoint: boolean;

  const dispatch = createEventDispatcher<{
    bookmark: void;
    contentChange: HTMLElement;
  }>();

  let scrollEl: HTMLElement | undefined;

  let contentEl: HTMLElement | undefined;

  let calculator: SectionCharacterStatsCalculator | undefined;

  let sections: Element[] = [];

  let concretePageManager: PageManagerPaginated | undefined;

  let concreteBookmarkManager: BookmarkManagerPaginated | undefined;

  let scrollWhenReady: boolean;

  let allowDisplay = false;

  let displayedHtml = '';

  let skipFirstHtmlLoad = true;

  let previousIntendedCount = 0;

  let useExploredCharCount = false;

  let wasResized = false;

  let bookmarkTopAdjustment: string | undefined;

  let bookmarkLeftAdjustment: string | undefined;

  let bookmarkRightAdjustment: string | undefined;

  let fontLoadingAdded = false;

  let currentSectionId = '';
  let dragOffsetX = 0;
  let isDraggingHorizontally = false;
  let flipOffsetX = 0;
  let flipOpacity = 1;
  let flipAnimateTransition = false;
  let touchStartX = 0;
  let touchStartY = 0;
  let touchAxisLock: 'h' | 'v' | null = null;
  let activeTouchId: number | null = null;
  let lastAnimatedDirection: 1 | -1 = 1;
  let prevScrollPositionForAnim = 0;
  let flipRafId: number | undefined;
  let flipClearTimer: number | undefined;
  let hadSelectionAtTouchStart = false;
  let selectionResetTimer: number | undefined;

  function isStudyNavigationBlocked(target?: EventTarget | null): boolean {
    const isBlockedTarget = target instanceof Element && Boolean(
      target.closest('[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]')
    );
    return shouldBlockReaderNavigation({
      studyUiOpen: document.documentElement.dataset.komeliaStudyActive === 'true',
      hasSelection: Boolean(window.getSelection()?.toString().trim()),
      hadSelectionAtGestureStart: hadSelectionAtTouchStart,
      isStudyTarget: isBlockedTarget,
      suppressUntil: getStudyNavigationSuppressUntil(),
    });
  }

  function prefersReducedMotion(): boolean {
    return typeof window !== 'undefined' &&
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  const width$ = new Subject<number>();

  const height$ = new Subject<number>();

  const sectionIndex$ = new BehaviorSubject<number>(-1);

  const pageChange$ = new Subject<boolean>();

  const virtualScrollPos$ = new BehaviorSubject(0);

  const sectionRenderComplete$ = new Subject<number>();

  const sectionReady$ = new Subject<SectionCharacterStatsCalculator>();

  const currentSection$ = sectionIndex$.pipe(map((index) => sections[index]?.innerHTML || ''));

  const cssClassOverflowHidden = 'overflow-hidden';

  const gap = 40;

  const destroy$ = new Subject<void>();
  let pendingChapterNavigation: Subscription | undefined;

  $: bookmarkData.then((data) => {
    useExploredCharCount = false;
    updateBookmarkScreen(data);
  });

  $: if (width) width$.next(width);

  $: if (height) height$.next(height);

  $: columnCount = verticalMode ? 1 : pageColumns || Math.ceil(width / 1000);

  $: {
    if (htmlContent) {
      scrollWhenReady = true;
    }
  }

  $: {
    const tempContainer = document.createElement('div');
    tempContainer.innerHTML = htmlContent;
    sections = Array.from(tempContainer.children);
    sectionIndex$.next(0);
  }

  $: {
    if (contentEl && scrollEl && sections) {
      concretePageManager = new PageManagerPaginated(
        contentEl,
        scrollEl,
        sections,
        sectionIndex$,
        virtualScrollPos$,
        width,
        height,
        gap,
        verticalMode,
        pageChange$,
        sectionRenderComplete$
      );
      pageManager = concretePageManager;
    }
  }

  $: {
    if (calculator && width && height ) {
      const c = calculator;
      requestAnimationFrame(() => {
        onContentDisplayChange(c);
      });
    }
  }

  $: {
    if (calculator ) {
      const sectionIndex = sectionIndex$.getValue();
      const section = sections[sectionIndex];

      currentSectionId = section?.id.startsWith('ttu-') ? section.id : '';

      sectionRenderComplete$.next(sectionIndex);
    }
  }

  $: {
    if (calculator && concretePageManager) {
      concreteBookmarkManager = new BookmarkManagerPaginated(
        calculator,
        concretePageManager,
        sectionReady$,
        sectionIndex$,
        (c) => (previousIntendedCount = c)
      );
      bookmarkManager = concreteBookmarkManager;
    }
  }

  // because Yomitan popup creates overflow on vertical-rl
  $: document.body.classList.add(cssClassOverflowHidden);

  $: updateAfterCustomReadingPointUpdate(customReadingPointRange);

  /** Experimental Code - May be removed any time without warning */
  onMount(() => {
    document.addEventListener('ttu-action', handleAction, false);
    pageChange$.pipe(takeUntil(destroy$)).subscribe((isUser) => {
      const currentPos = virtualScrollPos$.getValue();
      if (currentPos !== prevScrollPositionForAnim) {
        lastAnimatedDirection = currentPos > prevScrollPositionForAnim ? 1 : -1;
        prevScrollPositionForAnim = currentPos;
      }
      if (isUser && $immersionState$.pageTurnAnimation && !prefersReducedMotion()) {
        triggerPageTurnAnimation(lastAnimatedDirection);
      }
    });
  });

  async function handleAction({detail}: any) {
    if (!detail.type || !calculator || !concretePageManager) {
      return;
    }

    if (detail.type === 'cue') {
      const targetSection = getTargetSection(detail.selector);

      if (targetSection === -1) {
        return;
      }

      const currentSection = sectionIndex$.getValue();

      if (currentSection !== targetSection) {
        const waitForSection = new Promise<void>((resolve) => {
          sectionReady$.pipe(take(1)).subscribe(() => resolve());
        });

        sectionIndex$.next(targetSection);
        concretePageManager.scrollTo(0, false);

        await waitForSection;
      }

      const scrollPos = getTargetScrollPos(calculator, detail.selector);

      if (scrollPos < 0) {
        return;
      }

      concretePageManager.scrollTo(scrollPos, true);

      if (currentSection !== targetSection) {
        document.dispatchEvent(new CustomEvent(SECTION_CHANGE));
      }
    }
  }

  function getTargetSection(selector: string) {
    let targetSection = -1;

    for (let index = 0, {length} = sections; index < length; index += 1) {
      const element = getExternalTargetElement(sections[index], selector);

      if (element) {
        targetSection = index;
        break;
      }
    }

    return targetSection;
  }

  function getTargetScrollPos(
    calculatorInstance: SectionCharacterStatsCalculator,
    selector: string
  ) {
    const targetElement = getExternalTargetElement(document, selector);
    const nodeRange = document.createRange();

    if (!targetElement) {
      return -1;
    }

    nodeRange.setStart(targetElement, 0);
    nodeRange.setEnd(targetElement, targetElement.childNodes.length);

    return calculatorInstance.getScrollPosByCharCount(
      calculatorInstance.calcExploredCharCount(nodeRange)
    );
  }

  /** Experimental Code - May be removed any time without warning */

  function onTouchStart(ev: TouchEvent) {
    if (selectionResetTimer !== undefined) {
      window.clearTimeout(selectionResetTimer);
      selectionResetTimer = undefined;
    }
    hadSelectionAtTouchStart = Boolean(window.getSelection()?.toString().trim());
    if ($skipKeyDownListener$ || isStudyNavigationBlocked(ev.target)) {
      activeTouchId = null;
      return;
    }
    if (!$immersionState$.pageTurnAnimation || prefersReducedMotion()) return;
    if (ev.touches.length !== 1) return;
    const touch = ev.touches[0];
    activeTouchId = touch.identifier;
    touchStartX = touch.clientX;
    touchStartY = touch.clientY;
    touchAxisLock = null;
    isDraggingHorizontally = false;
    dragOffsetX = 0;
  }

  function onTouchMove(ev: TouchEvent) {
    if (activeTouchId === null) return;
    if (isStudyNavigationBlocked(ev.target)) {
      activeTouchId = null;
      touchAxisLock = null;
      isDraggingHorizontally = false;
      dragOffsetX = 0;
      return;
    }
    const touch = Array.from(ev.touches).find((t) => t.identifier === activeTouchId);
    if (!touch) return;
    const dx = touch.clientX - touchStartX;
    const dy = touch.clientY - touchStartY;
    if (!touchAxisLock) {
      if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
      touchAxisLock = Math.abs(dx) > Math.abs(dy) * 1.15 ? 'h' : 'v';
    }
    if (touchAxisLock === 'h') {
      isDraggingHorizontally = true;
      const damped = dx * 0.28;
      dragOffsetX = Math.max(-42, Math.min(42, damped));
    }
  }

  function resetTouchDrag() {
    activeTouchId = null;
    touchAxisLock = null;
    isDraggingHorizontally = false;
    dragOffsetX = 0;
    if (selectionResetTimer !== undefined) window.clearTimeout(selectionResetTimer);
    selectionResetTimer = window.setTimeout(() => {
      hadSelectionAtTouchStart = false;
      selectionResetTimer = undefined;
    }, 0);
  }

  function triggerPageTurnAnimation(direction: 1 | -1) {
    if (flipRafId !== undefined) cancelAnimationFrame(flipRafId);
    if (flipClearTimer !== undefined) window.clearTimeout(flipClearTimer);
    const signedOffset = (verticalMode ? -direction : direction) * 18;
    flipAnimateTransition = false;
    flipOffsetX = signedOffset;
    flipOpacity = 0.9;
    flipRafId = requestAnimationFrame(() => {
      flipRafId = requestAnimationFrame(() => {
        flipAnimateTransition = true;
        flipOffsetX = 0;
        flipOpacity = 1;
        flipClearTimer = window.setTimeout(() => {
          flipAnimateTransition = false;
        }, 220);
      });
    });
  }

  onDestroy(() => {
    if (flipRafId !== undefined) cancelAnimationFrame(flipRafId);
    if (flipClearTimer !== undefined) window.clearTimeout(flipClearTimer);
    if (selectionResetTimer !== undefined) window.clearTimeout(selectionResetTimer);
    document.removeEventListener('ttu-action', handleAction, false);

    document.body.classList.remove(cssClassOverflowHidden);

    destroy$.next();
    destroy$.complete();
  });

  combineLatest([width$, height$])
    .pipe(
      skip(1),
      switchMap(() => sectionReady$.pipe(take(1))),
      takeUntil(destroy$)
    )
    .subscribe(() => {
      bookmarkData.then((data) => {
        if (!calculator || !concretePageManager) return;

        const useBookmark =
          data?.exploredCharCount &&
          isBookmarkScreen &&
          (data.exploredCharCount === exploredCharCount ||
            data.exploredCharCount === previousIntendedCount);

        const scrollPos = calculator.getScrollPosByCharCount(
          useBookmark && data.exploredCharCount === exploredCharCount
            ? data.exploredCharCount
            : previousIntendedCount
        );

        if (scrollPos < 0) return;

        wasResized = !useBookmark;

        concretePageManager.scrollTo(scrollPos, false);
      });
    });

  pageChange$.pipe(takeUntil(destroy$)).subscribe((isUser) => {
    if (!calculator) return;

    showCustomReadingPoint = false;

    pulseElement(customReadingPointRange?.endContainer?.parentElement, 'remove', 1);

    customReadingPointRange = undefined;
    exploredCharCount = calculator.calcExploredCharCount(customReadingPointRange);

    if (isUser) {
      previousIntendedCount = exploredCharCount;

      if ($selectionToBookmarkEnabled$) {
        clearRange(window);
      }
    }

    bookmarkData.then((data) => {
      useExploredCharCount = isUser || wasResized;
      updateBookmarkScreen(data);
      wasResized = false;
    });
  });

  if (autoBookmark) {
    pageChange$
      .pipe(debounceTime(autoBookmarkTime * 1000), takeUntil(destroy$))
      .subscribe((isUser) => {
        if (isUser) {
          dispatch('bookmark');
        }
      });
  }

  currentSection$.pipe(distinctUntilChanged(), takeUntil(destroy$)).subscribe(() => {
    allowDisplay = false;
  });

  currentSection$.pipe(takeUntil(destroy$)).subscribe((html) => {
    const nestAnimationFrame = (fn: () => void, count: number) => {
      if (count === 0) {
        fn();
        return;
      }
      requestAnimationFrame(() => nestAnimationFrame(fn, count - 1));
    };

    // 2x for loading screen to render
    nestAnimationFrame(() => {
      displayedHtml = html;
    }, 2);
  });

  fromEvent<WheelEvent>(document.body, 'wheel', {passive: true})
    .pipe(
      filter((ev) => !$disableWheelNavigation$ && !$skipKeyDownListener$ && !isStudyNavigationBlocked(ev.target)),
      throttleTime(50),
      takeUntil(destroy$)
    )
    .subscribe((ev) => {
      let multiplier = (ev.deltaX < 0 ? -1 : 1) * (verticalMode ? -1 : 1);
      if (!ev.deltaX) {
        multiplier = ev.deltaY < 0 ? -1 : 1;
      }
      concretePageManager?.flipPage(multiplier as -1 | 1);
    });

  function updateAfterCustomReadingPointUpdate(updatedCustomReadingPosition: Range | undefined) {
    if (!calculator) {
      return;
    }

    exploredCharCount = calculator.calcExploredCharCount(updatedCustomReadingPosition);
    previousIntendedCount = exploredCharCount;

    updateSectionData(updatedCustomReadingPosition);
  }

  function updateSectionData(updatedCustomReadingRange: Range | undefined) {
    if (!concretePageManager || !calculator) {
      return;
    }

    concretePageManager.updateSectionDataByOffset(
      calculator.getOffsetToRange(updatedCustomReadingRange, columnCount)
    );
  }

  function onHtmlLoad() {
    if (skipFirstHtmlLoad) {
      skipFirstHtmlLoad = false;
      return;
    }
    if (!scrollEl) return;

    calculator = new SectionCharacterStatsCalculator(
      scrollEl,
      sections,
      virtualScrollPos$,
      () => width,
      () => height,
      () => gap,
      verticalMode,
      scrollEl,
      document
    );
    exploredCharCount = 0;
    previousIntendedCount = 0;
    bookCharCount = calculator.charCount;


    triggerContentChange();
    // let fontLoaded = false;
    //
    // try {
    //   fontLoaded = document.fonts.check(`${fontSize}px ${fontFamilyGroupOne || 'Noto Serif JP'}`);
    // } catch (error: any) {
    //   logger.error(`Error checking Font Load: ${error.message}`);
    //   fontLoaded = true;
    // }
    //
    // if (fontLoaded || fontLoadingAdded) {
    //   triggerContentChange();
    // } else if (!fontLoadingAdded) {
    //   fontLoadingAdded = true;
    //
    //   const timeout = isStoredFont(fontFamilyGroupOne, $userFonts$) ? 30000 : 10000;
    //   const fontLoadTimer = setTimeout(() => {
    //     logger.error(`Error loading primary Font: ${fontFamilyGroupOne}`);
    //     triggerContentChange();
    //   }, timeout);
    //
    //   document.fonts.addEventListener('loadingdone', () => {
    //     clearTimeout(fontLoadTimer);
    //     triggerContentChange();
    //   });
    // }

  }

  function triggerContentChange() {
    if (!calculator || !scrollEl) return;

    calculator.updateCurrentSection(sectionIndex$.getValue());
    dispatch('contentChange', scrollEl);
  }

  function onContentDisplayChange(_calculator: SectionCharacterStatsCalculator) {
    _calculator.updateParagraphPos();
    exploredCharCount = _calculator.calcExploredCharCount(customReadingPointRange);
    sectionReady$.next(_calculator);

    if (scrollWhenReady) {
      scrollWhenReady = false;
      bookmarkData.then((data) => {
        if (!data || !bookmarkManager) return;
        exploredCharCount = data.exploredCharCount || 0;
        bookmarkManager.scrollToBookmark(data);
      });
    } else if (!wasResized) {
      bookmarkData.then(updateBookmarkScreen);
    }
    allowDisplay = true;
  }

  function updateBookmarkScreen(data: BookmarkData | undefined) {
    const bookmarkCharCount = data?.exploredCharCount;
    if (!calculator || !bookmarkCharCount) return;

    const result = calculator.checkBookmarkOnScreen(bookmarkCharCount);

    if (scrollEl && result.isBookmarkScreen) {
      const dimentionAdjustment = Number(
        getComputedStyle(scrollEl)[verticalMode ? 'marginTop' : 'marginRight'].replace(/px$/, '')
      );

      if (!result.bookmarkPos) {
        setDefaultBookmarkPositions(dimentionAdjustment);
      } else if (verticalMode) {
        bookmarkTopAdjustment = dimentionAdjustment ? `${dimentionAdjustment}px` : '0.5rem';
        bookmarkLeftAdjustment = `${result.bookmarkPos.left}px`;
        bookmarkRightAdjustment = undefined;
      } else {
        bookmarkTopAdjustment = `${result.bookmarkPos.top}px`;
        bookmarkRightAdjustment = undefined;
        bookmarkLeftAdjustment =
          result.bookmarkPos.left > 0
            ? `calc(${result.bookmarkPos.left}px - ${$isMobile$ ? '15' : '20'}px)`
            : `calc(${Math.max($isMobile$ ? 15 : 20, dimentionAdjustment)}px)`;
      }
    } else {
      setDefaultBookmarkPositions(0);
    }

    if (result.isBookmarkScreen && data.exploredCharCount) {
      if (result.node && !useExploredCharCount && !result.isFirstNode) {
        updateSectionData(createRange(result.node));
      } else if (result.isFirstNode) {
        updateSectionData(undefined);
      }

      exploredCharCount = useExploredCharCount ? exploredCharCount : data.exploredCharCount;
      previousIntendedCount = exploredCharCount;
    }

    useExploredCharCount = true;
    isBookmarkScreen = result.isBookmarkScreen;
  }

  function setDefaultBookmarkPositions(dimensionAdjustment: number) {
    if (verticalMode) {
      bookmarkTopAdjustment = dimensionAdjustment ? `${dimensionAdjustment}px` : '0.5rem';
      bookmarkLeftAdjustment = $firstDimensionMargin$
        ? `${width - $firstDimensionMargin$}px`
        : undefined;
      bookmarkRightAdjustment = $firstDimensionMargin$ ? undefined : '0.75rem';
    } else {
      bookmarkTopAdjustment = $firstDimensionMargin$ ? `${$firstDimensionMargin$}px` : '0.5rem';
      bookmarkLeftAdjustment = dimensionAdjustment
        ? `calc(${dimensionAdjustment}px + 0.75rem)`
        : '0.75rem';
      bookmarkRightAdjustment = undefined;
    }
  }

  function onSwipe(ev: CustomEvent<SwipePointerEventDetail>) {
    if (!concretePageManager || $skipKeyDownListener$ || isStudyNavigationBlocked(ev.target)) return;
    if (ev.detail.direction !== 'left' && ev.detail.direction !== 'right') return;
    const swipeLeft = ev.detail.direction === 'left';
    const nextPage = verticalMode ? !swipeLeft : swipeLeft;
    lastAnimatedDirection = nextPage ? 1 : -1;
    concretePageManager.flipPage(nextPage ? 1 : -1);
  }

  function onKeydown(ev: KeyboardEvent) {
    if (
      !concretePageManager ||
      $skipKeyDownListener$ ||
      isStudyNavigationBlocked(ev.target) ||
      (ev.target instanceof HTMLElement && (ev.target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(ev.target.tagName))) ||
      ev.altKey ||
      ev.ctrlKey ||
      ev.shiftKey ||
      ev.metaKey ||
      ev.repeat
    )
      return;
    switch (ev.code) {
      case 'ArrowLeft':
        concretePageManager[verticalMode ? 'nextPage' : 'prevPage']();
        break;
      case 'ArrowRight':
        concretePageManager[verticalMode ? 'prevPage' : 'nextPage']();
        break;
      case 'ArrowUp':
        concretePageManager.prevPage();
        break;
      case 'ArrowDown':
        concretePageManager.nextPage();
        break;
      default:
    }
  }

  function findElementById(root: Element | undefined, id: string): Element | undefined {
    if (!root || !id) return undefined;
    if (root.id === id) return root;
    return Array.from(root.querySelectorAll('[id]')).find(element => element.id === id);
  }

  function decodeAnchorId(value: string): string {
    try { return decodeURIComponent(value); } catch { return value; }
  }

  nextChapter$.pipe(takeUntil(destroy$)).subscribe((chapterId) => {
    pendingChapterNavigation?.unsubscribe();
    const resource = chapterId.split('#')[0];
    let anchorId = chapterId.includes('#') ? decodeAnchorId(chapterId.slice(resource.length + 1)) : '';
    let nextSectionIndex = sections.findIndex(section => section.id === resource);
    if (nextSectionIndex < 0 && !anchorId) {
      anchorId = decodeAnchorId(chapterId);
      nextSectionIndex = sections.findIndex(section => !!findElementById(section, anchorId));
    }
    if (nextSectionIndex < 0 || !concretePageManager) return;

    const section = sections[nextSectionIndex];
    const sourceAnchor = findElementById(section, anchorId);
    if (!sourceAnchor || sourceAnchor === section) {
      if (sectionIndex$.getValue() !== nextSectionIndex) sectionIndex$.next(nextSectionIndex);
      concretePageManager.scrollTo(0, true);
      return;
    }

    const navigateToAnchor = (readyCalculator: SectionCharacterStatsCalculator) => {
      const anchor = findElementById(contentEl, anchorId);
      if (!anchor || !contentEl || !concretePageManager) return;
      const textNodes = getParagraphNodes(contentEl);
      const targetNode = textNodes.find(node => node === anchor ||
        !!(anchor.compareDocumentPosition(node) & Node.DOCUMENT_POSITION_FOLLOWING)) ?? textNodes[textNodes.length - 1];
      if (!targetNode) {
        concretePageManager.scrollTo(0, true);
        return;
      }
      const range = document.createRange();
      range.selectNode(targetNode);
      const characterCount = readyCalculator.calcExploredCharCount(range);
      const position = readyCalculator.getScrollPosByCharCount(characterCount);
      if (position >= 0) concretePageManager.scrollTo(position, true);
    };

    if (sectionIndex$.getValue() === nextSectionIndex && calculator && findElementById(contentEl, anchorId)) {
      navigateToAnchor(calculator);
      return;
    }
    pendingChapterNavigation = sectionReady$.pipe(
      filter(() => sectionIndex$.getValue() === nextSectionIndex && !!findElementById(contentEl, anchorId)),
      take(1),
      takeUntil(destroy$),
    ).subscribe(navigateToAnchor);
    if (sectionIndex$.getValue() !== nextSectionIndex) sectionIndex$.next(nextSectionIndex);
  });
</script>

<div
    bind:this={scrollEl}
    style:color={fontColor}
    style:font-size="{fontSize}px"
    style:line-height={lineHeight}
    style:padding-top={!verticalMode && firstDimensionMargin
    ? `${firstDimensionMargin}px`
    : undefined}
    style:padding-bottom={!verticalMode && firstDimensionMargin
    ? `${firstDimensionMargin}px`
    : undefined}
    style:padding-left={verticalMode && firstDimensionMargin
    ? `${firstDimensionMargin}px`
    : undefined}
    style:padding-right={verticalMode && firstDimensionMargin
    ? `${firstDimensionMargin}px`
    : undefined}
    style:max-width={width ? `${width}px` : undefined}
    style:max-height={verticalMode && height ? `${height}px` : undefined}
    style:--font-family-serif={fontFamilyGroupOne.familyName}
    style:--font-family-sans-serif={fontFamilyGroupTwo.familyName}
    style:--book-content-hint-furigana-font-color={hintFuriganaFontColor}
    style:--book-content-hint-furigana-shadow-color={hintFuriganaShadowColor}
    style:--book-content-child-width="{width}px"
    style:--book-content-child-height="{height}px"
    style:--book-content-child-column-width={!verticalMode && columnCount === 1 ? `${width}px` : ''}
    style:--book-content-column-count={columnCount}
    style:--book-content-image-max-width="{verticalMode
    ? width
    : (width + gap) / columnCount - gap}px"
    class:book-content--avoid-page-break={avoidPageBreak}
    class:book-content--writing-vertical-rl={verticalMode}
    class:book-content--writing-horizontal-rl={!verticalMode}
    class:book-content--hide-furigana={hideFurigana}
    class:book-content--hide-spoiler-image={hideSpoilerImage}
    class:book-content--furigana-style-hide={furiganaStyle === FuriganaStyle.Hide}
    class:book-content--furigana-style-partial={furiganaStyle === FuriganaStyle.Partial}
    class:book-content--furigana-style-toggle={furiganaStyle === FuriganaStyle.Toggle}
    class:book-content--furigana-style-full={furiganaStyle === FuriganaStyle.Full}
    class="book-content m-auto"
    style:transform={isDraggingHorizontally ? `translate3d(${dragOffsetX}px, 0, 0)` : flipOffsetX !== 0 ? `translate3d(${flipOffsetX}px, 0, 0)` : 'translate3d(0, 0, 0)'}
    style:opacity={flipOpacity}
    style:transition={isDraggingHorizontally ? 'none' : flipAnimateTransition ? 'transform 190ms cubic-bezier(0.22, 1, 0.36, 1), opacity 190ms ease-out' : 'transform 160ms ease-out'}
    on:touchstart|passive={onTouchStart}
    on:touchmove|passive={onTouchMove}
    on:touchend|passive={resetTouchDrag}
    on:touchcancel|passive={resetTouchDrag}
    use:swipe={{ timeframe: 500, minSwipeDistance: $swipeThreshold$, touchAction: 'pan-y' }}
    on:swipe={onSwipe}
>
  <div class="book-content-container" id={currentSectionId || null} bind:this={contentEl}>
    <HtmlRenderer html={displayedHtml} onLoad={onHtmlLoad}/>
  </div>
</div>

{#if !allowDisplay}
  <div
      class="fixed inset-0 flex h-full w-full items-center justify-center text-7xl"
      style:color={fontColor}
      style:background-color={backgroundColor}
  >
    <Fa icon={faSpinner} spin/>
  </div>
{/if}

{#if isBookmarkScreen}
  <div
      class="fixed h-3 w-3 text-base opacity-25 sm:text-xl"
      style:color={fontColor}
      style:top={bookmarkTopAdjustment}
      style:left={bookmarkLeftAdjustment}
      style:right={bookmarkRightAdjustment}
  >
    <Fa icon={faBookmark}/>
  </div>
{/if}

<svelte:window on:keydown={onKeydown}/>

<style lang="scss">
  @use '../styles';

  .book-content {
    overflow: hidden;
    width: var(--book-content-child-width, 95vh);
  }

  .book-content-container {
    column-count: var(--book-content-column-count, 1);
    column-width: var(
                    --book-content-child-column-width,
                    auto
    ); // required for WebKit + column-count 1
    column-gap: 40px;
    column-fill: auto;
    height: var(--book-content-child-height, 95vh);

    :global(.ttu-illustration-container) {
      max-width: var(--book-content-image-max-width, 95vh) !important;
      max-height: var(--book-content-child-height, 95vh) !important;
    }
  }

  .book-content {
    :global(svg),
    :global(img) {
      max-width: var(--book-content-image-max-width, 100vw);
      max-height: var(--book-content-child-height, 100vh);
    }

    &.book-content--avoid-page-break {
      :global(p) {
        break-inside: avoid;
      }
    }

    :global(.ttu-img-container) {
      // Needed for Blink rendering engine
      break-inside: avoid;
    }
  }

  .book-content--writing-vertical-rl {
    .book-content-container {
      column-width: var(--book-content-child-height, 100vh);
      width: 100%;
      height: auto;
    }

    :global(.book-content-container > *:not(.ttu-book-html-wrapper) > *:has(ruby):has(rt)),
    :global(
        .book-content-container
          > div.ttu-book-html-wrapper
          > div.ttu-book-body-wrapper
          > *
          > *:has(ruby):has(rt)
      ) {
      padding-right: 10px !important;
    }
  }

  .book-content--writing-horizontal-rl {
    :global(.book-content-container > *:not(.ttu-book-html-wrapper) > *:has(ruby):has(rt)),
    :global(
        .book-content-container
          > div.ttu-book-html-wrapper
          > div.ttu-book-body-wrapper
          > *
          > *:has(ruby):has(rt)
      ) {
      padding-top: 10px !important;
    }
  }
</style>

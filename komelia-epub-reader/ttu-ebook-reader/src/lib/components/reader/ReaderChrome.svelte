<script lang="ts">
  import {faBookmark as farBookmark} from '@fortawesome/free-regular-svg-icons';
  import {
    faBackwardStep,
    faBookmark as fasBookmark,
    faChevronLeft,
    faChevronRight,
    faCopy,
    faForwardStep,
    faList,
    faMinus,
    faPause,
    faPlay,
    faPlus
  } from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import {ViewMode} from '$lib/data/view-mode';
  import {t} from '$lib/i18n';

  interface Props {
    showHeader: boolean;
    showImageGallery: boolean;
    navigationOpen: boolean;
    studyUiOpen?: boolean;
    hasBookData: boolean;
    hasChapterData: boolean;
    hasPageManager: boolean;
    showFooter: boolean;
    bookCharCount: number;
    showCharacterCounter: boolean;
    readingProgressPercent: number;
    readingProgressLabel: string;
    activeChapterLabel: string;
    paperColor?: string;
    inkColor?: string;
    tooltipColor?: string;
    viewMode: ViewMode;
    autoScrollMultiplier: number;
    autoScrollEnabled: boolean;
    onOpenNavigation: () => void;
    onPreviousPage: () => void;
    onNextPage: () => void;
    onPreviousChapter: () => void;
    onNextChapter: () => void;
    onCopyProgress: (event: MouseEvent) => void;
    onToggleAutoScroll: () => void;
    onAutoScrollMultiplierChange: (offset: number) => void;
    isCurrentBookmarked?: boolean;
    onToggleBookmark?: () => void;
  }

  let {
    showHeader,
    showImageGallery,
    navigationOpen,
    studyUiOpen = false,
    hasBookData,
    hasChapterData,
    hasPageManager,
    showFooter,
    bookCharCount,
    showCharacterCounter,
    readingProgressPercent,
    readingProgressLabel,
    activeChapterLabel,
    paperColor,
    inkColor,
    tooltipColor,
    viewMode,
    autoScrollMultiplier,
    autoScrollEnabled,
    onOpenNavigation,
    onPreviousPage,
    onNextPage,
    onPreviousChapter,
    onNextChapter,
    onCopyProgress,
    onToggleAutoScroll,
    onAutoScrollMultiplierChange,
    isCurrentBookmarked = false,
    onToggleBookmark,
  }: Props = $props();

  function stopEvent(event: Event): void {
    event.stopPropagation();
  }

  let readerControlsVisible = $derived(
    hasBookData && !showHeader && !showFooter && !showImageGallery && !navigationOpen && !studyUiOpen
  );
</script>

{#if readerControlsVisible}
  <button
      data-komelia-chrome
      type="button"
      class="reader-edge-control writing-horizontal-tb fixed left-3 top-1/2 z-10 hidden h-14 w-11 -translate-y-1/2 items-center justify-center rounded-full bg-slate-950/82 text-white opacity-0 shadow-lg shadow-black/25 backdrop-blur-md transition hover:bg-slate-950 hover:opacity-100 focus-visible:opacity-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 disabled:pointer-events-none disabled:opacity-30 md:flex"
      aria-label={t('Previous page')}
      title={t('Previous page')}
      disabled={!hasPageManager}
      onpointerdown={stopEvent}
      ontouchstart={stopEvent}
      ontouchend={stopEvent}
      onclick={(event) => { stopEvent(event); onPreviousPage(); }}
  >
    <Fa icon={faChevronLeft}/>
  </button>
  <button
      data-komelia-chrome
      type="button"
      class="reader-edge-control writing-horizontal-tb fixed right-3 top-1/2 z-10 hidden h-14 w-11 -translate-y-1/2 items-center justify-center rounded-full bg-slate-950/82 text-white opacity-0 shadow-lg shadow-black/25 backdrop-blur-md transition hover:bg-slate-950 hover:opacity-100 focus-visible:opacity-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 disabled:pointer-events-none disabled:opacity-30 md:flex"
      aria-label={t('Next page')}
      title={t('Next page')}
      disabled={!hasPageManager}
      onpointerdown={stopEvent}
      ontouchstart={stopEvent}
      ontouchend={stopEvent}
      onclick={(event) => { stopEvent(event); onNextPage(); }}
  >
    <Fa icon={faChevronRight}/>
  </button>
{/if}

<div
    id="ttu-page-footer"
    class="writing-horizontal-tb pointer-events-none fixed inset-x-0 bottom-0 z-10"
    style:--komelia-reader-paper={paperColor}
    style:--komelia-reader-ink={inkColor}
    aria-live="polite"
>
  {#if bookCharCount}
    <div data-komelia-reader-progress-track class="h-1 w-full bg-black/10">
      <div
          class="h-full rounded-r-full bg-[#69c9ff] transition-[width] duration-200 ease-out"
          style:width={`${readingProgressPercent}%`}
      ></div>
    </div>
  {/if}

  {#if showFooter && bookCharCount}
    <div data-komelia-reader-progress-holder class="mx-auto mb-3 flex max-w-[calc(100vw-1.5rem)] items-center justify-center gap-2 px-3 sm:mb-4">
      <!-- svelte-ignore a11y_no_static_element_interactions -->
      <!-- svelte-ignore a11y_click_events_have_key_events -->
      <div data-komelia-chrome data-komelia-reader-progress
           class="pointer-events-auto flex max-w-full items-center gap-1 overflow-hidden rounded-full bg-slate-950/90 p-1 text-white shadow-xl shadow-black/30 backdrop-blur-md"
           onpointerdown={stopEvent}
           ontouchstart={stopEvent}
           ontouchend={stopEvent}
           onclick={stopEvent}>
        <button
            type="button"
            class="hidden h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 sm:flex"
            title={t('Previous chapter')}
            aria-label={t('Previous chapter')}
            onclick={onPreviousChapter}
        >
          <Fa icon={faBackwardStep}/>
        </button>
        <button
            type="button"
            class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 disabled:pointer-events-none disabled:opacity-40"
            title={t('Previous page')}
            aria-label={t('Previous page')}
            disabled={!hasPageManager}
            onclick={onPreviousPage}
        >
          <Fa icon={faChevronLeft}/>
        </button>

        <button
            type="button"
            title={t('Open navigation')}
            aria-label={t('Open navigation')}
            class="min-w-0 rounded-full px-3 py-2 text-left transition hover:bg-white/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80"
            class:invisible={!showCharacterCounter && !hasChapterData}
            style:color={tooltipColor}
            onclick={hasChapterData ? onOpenNavigation : onCopyProgress}
        >
          <span data-komelia-reader-progress-detail class="block max-w-[44vw] truncate text-[11px] font-medium leading-4 text-white/80 sm:max-w-xs">
            {activeChapterLabel}
          </span>
          <span data-komelia-reader-progress-detail class="flex items-center gap-2 text-xs font-semibold leading-4 text-white">
            <Fa icon={hasChapterData ? faList : faCopy}/>
            {readingProgressLabel}
          </span>
          <span data-komelia-reader-progress-summary title={readingProgressLabel}>
            {#if showCharacterCounter}
              {#if activeChapterLabel}
                <span class="block truncate text-xs leading-4">{activeChapterLabel}</span>
              {/if}
              <span class="block truncate text-xs leading-4">{readingProgressLabel}</span>
            {:else}
              {activeChapterLabel ? `${activeChapterLabel} · ` : ''}{Math.round(readingProgressPercent)}%
            {/if}
          </span>
        </button>

        <button
            type="button"
            class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 disabled:pointer-events-none disabled:opacity-40"
            title={t('Next page')}
            aria-label={t('Next page')}
            disabled={!hasPageManager}
            onclick={onNextPage}
        >
          <Fa icon={faChevronRight}/>
        </button>
        <button
            type="button"
            class="hidden h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 sm:flex"
            title={t('Next chapter')}
            aria-label={t('Next chapter')}
            onclick={onNextChapter}
        >
          <Fa icon={faForwardStep}/>
        </button>

        {#if onToggleBookmark}
          <button
              type="button"
              class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95"
              title={t(isCurrentBookmarked ? 'Remove bookmark' : 'Add bookmark')}
              aria-label={t(isCurrentBookmarked ? 'Remove bookmark' : 'Add bookmark')}
              aria-pressed={isCurrentBookmarked}
              onclick={onToggleBookmark}
          >
            <Fa icon={isCurrentBookmarked ? fasBookmark : farBookmark}/>
          </button>
        {/if}

        {#if viewMode === ViewMode.Continuous}
          <div class="hidden h-8 w-px bg-white/15 sm:block"></div>
          <button
              type="button"
              class="hidden h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 sm:flex"
              title={t('Decrease auto-scroll speed')}
              aria-label={t('Decrease auto-scroll speed')}
              onclick={() => onAutoScrollMultiplierChange(-1)}
          >
            <Fa icon={faMinus}/>
          </button>
          <button
              type="button"
              class="hidden h-10 items-center justify-center gap-2 rounded-full px-3 text-xs font-semibold text-white transition hover:bg-white/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 sm:flex"
              title={t('Toggle auto-scroll')}
              aria-label={t('Toggle auto-scroll')}
              aria-pressed={autoScrollEnabled}
              onclick={onToggleAutoScroll}
          >
            <Fa icon={autoScrollEnabled ? faPause : faPlay}/>
            {autoScrollMultiplier}x
          </button>
          <button
              type="button"
              class="hidden h-10 w-10 shrink-0 items-center justify-center rounded-full text-white/85 transition hover:bg-white/10 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80 active:scale-95 sm:flex"
              title={t('Increase auto-scroll speed')}
              aria-label={t('Increase auto-scroll speed')}
              onclick={() => onAutoScrollMultiplierChange(1)}
          >
            <Fa icon={faPlus}/>
          </button>
        {/if}
      </div>
    </div>
  {/if}
</div>

<style>
  @media (hover: none) {
    .reader-edge-control { display: none !important; }
  }
</style>

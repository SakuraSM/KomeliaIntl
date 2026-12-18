<script lang="ts">
  import {faBookmark as farBookmark} from '@fortawesome/free-regular-svg-icons';
  import {faBookmark as fasBookmark, faChevronDown, faChevronRight, faFileExport, faPen, faTrashCan, faXmark} from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import {fly} from 'svelte/transition';
  import {quintInOut} from 'svelte/easing';
  import {
    getChapterData,
    nextChapter$,
    type SectionWithProgress
  } from '$lib/components/book-reader/book-toc/book-toc';
  import type {ReaderAnnotation} from '$lib/data/reader-annotation';
  import type {NativeReaderBookmarkDto} from '$lib/external';
  import type {TocEntry} from '$lib/data/books-db';
  import type {ReaderSearchResult} from '$lib/functions/reader-interactions';
  import ReaderSearchPanel from '$lib/components/reader/ReaderSearchPanel.svelte';
  import {t} from '$lib/i18n';
  import {tick, onMount} from 'svelte';
  import {focusableDialogElements, trapDialogFocus} from '$lib/functions/dialog-focus';
  import {findCurrentTocPath} from '$lib/functions/reader-toc-location';
  import {prefersReducedChromeMotion} from '../../../../../shared/chrome-appearance.mjs';

  type DrawerTab = 'toc' | 'search' | 'bookmarks' | 'marks';

  interface Props {
    sectionData: SectionWithProgress[];
    toc?: TocEntry[];
    verticalMode: boolean;
    exploredCharCount: number;
    fontColor?: string;
    backgroundColor?: string;
    searchQuery: string;
    searchResults: ReaderSearchResult[];
    activeSearchResultId?: string;
    annotations: ReaderAnnotation[];
    bookmarks?: NativeReaderBookmarkDto[];
    isCurrentBookmarked?: boolean;
    onToggleCurrentBookmark?: () => void;
    onBookmarkClick?: (bookmark: NativeReaderBookmarkDto) => void;
    onBookmarkDelete?: (bookmark: NativeReaderBookmarkDto) => void;
    onClose: () => void;
    onSearchQueryInput: (query: string) => void;
    onPreviousSearchResult: () => void;
    onNextSearchResult: () => void;
    onSearchResultClick: (result: ReaderSearchResult) => void;
    onAnnotationClick: (annotation: ReaderAnnotation) => void;
    onAnnotationEdit?: (annotation: ReaderAnnotation) => void;
    onAnnotationDelete: (annotation: ReaderAnnotation) => void;
    onExportMarkdown?: () => void;
    bookTitle?: string;
  }

  let {
    sectionData,
    toc = [],
    verticalMode,
    fontColor,
    backgroundColor,
    searchQuery,
    searchResults,
    activeSearchResultId,
    annotations,
    bookmarks = [],
    isCurrentBookmarked = false,
    onToggleCurrentBookmark,
    onBookmarkClick,
    onBookmarkDelete,
    onClose,
    onSearchQueryInput,
    onPreviousSearchResult,
    onNextSearchResult,
    onSearchResultClick,
    onAnnotationClick,
    onAnnotationEdit,
    onAnnotationDelete,
    onExportMarkdown,
    bookTitle = ''
  }: Props = $props();

  let activeTab: DrawerTab = $state('toc');
  let expandedEntries: string[] = $state([]);

  let chapters = $derived(sectionData.filter((section) => !section.parentChapter));
  let hasNavigableToc = $derived(hasTocTarget(toc));
  let currentChapterIndex = $derived(sectionData.length ? getChapterData(sectionData)[1] : -1);
  let currentTocPath: string | undefined = $state();

  let drawer: HTMLElement | undefined = $state();
  onMount(() => {
    currentTocPath = findCurrentTocPath({entries: toc, sections: sectionData, verticalMode, document});
    const pathParts = currentTocPath?.split('.') ?? [];
    expandedEntries = pathParts.slice(0, -1).map((_, index) => pathParts.slice(0, index + 1).join('.'));
    const trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    void tick().then(() => focusableDialogElements(drawer)[0]?.focus());
    return () => trigger?.focus();
  });
  function handleDrawerKeydown(event: KeyboardEvent): void {
    if (event.defaultPrevented || !drawer?.contains(document.activeElement)) return;
    if (event.key === 'Escape') { event.preventDefault(); onClose(); return; }
    trapDialogFocus(drawer, event);
  }

  function goToChapter(chapter: SectionWithProgress) {
    nextChapter$.next(chapter.reference);
    onClose();
  }

  function hasTocTarget(entries: TocEntry[]): boolean {
    return entries.some(entry => !!entry.reference || hasTocTarget(entry.children ?? []));
  }

  function toggleEntry(path: string): void {
    expandedEntries = expandedEntries.includes(path)
      ? expandedEntries.filter(entry => entry !== path)
      : [...expandedEntries, path];
  }

  function goToTocEntry(reference: string): void {
    nextChapter$.next(reference);
    onClose();
  }

</script>

<svelte:window onkeydown={handleDrawerKeydown}/>
<button
    type="button"
    data-komelia-study-ui
    class="komelia-navigation-scrim"
    aria-label={t('Close navigation')}
    onpointerdown={(event) => event.stopPropagation()}
    ontouchstart={(event) => event.stopPropagation()}
    ontouchmove={(event) => event.stopPropagation()}
    ontouchend={(event) => event.stopPropagation()}
    onclick={(event) => {
      event.stopPropagation();
      onClose();
    }}
></button>
<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_noninteractive_element_interactions -->
<aside
    bind:this={drawer}
    data-komelia-chrome data-komelia-popup data-komelia-reader-contents data-komelia-study-ui
    class="komelia-navigation-sheet writing-horizontal-tb flex flex-col shadow-2xl shadow-black/25"
    style:color={fontColor}
    style:background-color={backgroundColor}
    in:fly|local={{ y: 40, duration: prefersReducedChromeMotion() ? 0 : 130, easing: quintInOut }}
    role="dialog"
    aria-modal="true"
    aria-label={t('Reader navigation')}
    onpointerdown={(event) => event.stopPropagation()}
    ontouchstart={(event) => event.stopPropagation()}
    ontouchmove={(event) => event.stopPropagation()}
    ontouchend={(event) => event.stopPropagation()}
    onclick={(event) => event.stopPropagation()}
>
  <div class="komelia-sheet-handle" aria-hidden="true"></div>
  <header class="navigation-header">
    <h2><span class="navigation-mode"><select aria-label={t('Navigation type')} value={activeTab}
        onchange={(event) => {
          const value = event.currentTarget.value;
          if (value === 'toc' || value === 'search' || value === 'bookmarks' || value === 'marks') activeTab = value;
        }}>
      <option value="toc">{t('Table of Contents')}</option>
      <option value="search">{t('Search')}</option>
      <option value="bookmarks">{t('Bookmarks')}</option>
      <option value="marks">{t('Marks')}</option>
    </select><Fa icon={faChevronDown}/></span></h2>
    <button type="button" aria-label={t('Close navigation')} onclick={onClose}><Fa icon={faXmark}/></button>
  </header>
  <div class="navigation-summary" title={t(verticalMode ? 'Vertical' : 'Horizontal')}>
    <span>{bookTitle}</span><span>· {t('{count} chapters', {count: hasNavigableToc ? toc.length : chapters.length})}</span>
  </div>

  <div class="navigation-body min-h-0 flex-1 overflow-hidden">
    {#if activeTab === 'toc'}
      <section class="flex h-full flex-col gap-3" aria-label={t('Table of Contents')}>
        <ol class="navigation-chapters min-h-0 flex-1 overflow-auto pb-8">
          {#if hasNavigableToc}
            {@render tocRows(toc, '')}
          {:else}
          {#each chapters as chapter, index (chapter.reference)}
            <li>
              <button
                  type="button"
                  class="navigation-chapter"

                  aria-current={index === currentChapterIndex ? 'location' : undefined}
                  onclick={() => goToChapter(chapter)}
              >
                <span class="block text-sm font-medium">{chapter.label || t('Chapter {number}', {number: index + 1})}</span>
                <Fa icon={faChevronRight}/>
                {#if index === currentChapterIndex}<span class="sr-only">{t('Current chapter')}</span>{/if}
              </button>
            </li>
          {/each}
          {/if}
        </ol>
      </section>
    {:else if activeTab === 'search'}
      <ReaderSearchPanel
          query={searchQuery}
          results={searchResults}
          activeResultId={activeSearchResultId}
          onQueryInput={onSearchQueryInput}
          onPreviousResult={onPreviousSearchResult}
          onNextResult={onNextSearchResult}
          onResultClick={onSearchResultClick}
      />
    {:else if activeTab === 'bookmarks'}
      <section class="flex h-full flex-col gap-3" aria-label={t('Bookmarks')}>
        <div class="flex items-center justify-between gap-2 text-sm text-current">
          <span>{bookmarks.length ? t('{count} bookmarks', {count: bookmarks.length}) : t('No bookmarks yet')}</span>
          {#if onToggleCurrentBookmark}
            <button
                type="button"
                class="flex h-9 items-center gap-1.5 rounded-xl border border-current/20 px-3 text-xs font-medium transition hover:bg-current/10"
                aria-pressed={isCurrentBookmarked}
                onclick={onToggleCurrentBookmark}
            >
              <Fa icon={isCurrentBookmarked ? fasBookmark : farBookmark}/>
              <span>{t(isCurrentBookmarked ? 'Remove bookmark' : 'Add bookmark')}</span>
            </button>
          {/if}
        </div>
        <ol class="min-h-0 flex-1 space-y-2 overflow-auto pb-8">
          {#each bookmarks as bookmark (bookmark.id)}
            <li class="rounded-lg border border-current/10 p-2">
              <button
                  type="button"
                  class="flex w-full items-start gap-2.5 rounded-lg px-2 py-2 text-left transition hover:bg-current/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#70d9ff]/70"
                  onclick={() => onBookmarkClick?.(bookmark)}
              >
                <span class="mt-1 shrink-0 opacity-80"><Fa icon={fasBookmark}/></span>
                <span class="min-w-0 flex-1">
                  <span class="block truncate text-sm font-medium">{bookmark.label || bookmark.chapterTitle || bookmark.chapterHref}</span>
                  {#if bookmark.excerpt?.trim()}
                    <span class="mt-1 block max-h-[3.5rem] overflow-hidden text-xs leading-5 opacity-85">{bookmark.excerpt}</span>
                  {/if}
                  <span class="mt-1 block text-xs opacity-65">
                    {#if typeof bookmark.progression === 'number'}
                      {Math.round(bookmark.progression * 100)}%
                    {:else if bookmark.characterOffset}
                      {t('Position {position}', {position: bookmark.characterOffset})}
                    {/if}
                  </span>
                </span>
              </button>
              {#if onBookmarkDelete}
                <div class="mt-1 flex justify-end gap-1">
                  <button
                      type="button"
                      class="flex h-8 items-center gap-2 rounded-xl px-3 text-xs text-current/70 transition hover:bg-red-500/15 hover:text-red-500 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-red-400/70"
                      aria-label={t('Delete bookmark')}
                      onclick={() => onBookmarkDelete?.(bookmark)}
                  >
                    <Fa icon={faTrashCan}/>
                    {t('Delete')}
                  </button>
                </div>
              {/if}
            </li>
          {/each}
        </ol>
      </section>
    {:else}
      <section class="flex h-full flex-col gap-3" aria-label={t('Marks')}>
        <div class="flex items-center justify-between gap-2 text-sm text-current">
          <span>{annotations.length ? t('{count} highlights', {count: annotations.length}) : t('No highlights yet')}</span>
          {#if annotations.length && onExportMarkdown}
            <button
                type="button"
                class="flex h-8 items-center gap-1.5 rounded-xl border border-current/20 px-3 text-xs font-medium transition hover:bg-current/10"
                onclick={onExportMarkdown}
            >
              <Fa icon={faFileExport}/>
              <span>{t('Export Markdown')}</span>
            </button>
          {/if}
        </div>
        <ol class="min-h-0 flex-1 space-y-2 overflow-auto pb-8">
          {#each annotations as annotation (annotation.id)}
            <li class="rounded-lg border border-current/10 p-2">
              <button
                  type="button"
                  class="flex w-full items-start gap-2.5 rounded-lg px-2 py-2 text-left transition hover:bg-current/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#70d9ff]/70"
                  onclick={() => onAnnotationClick(annotation)}
              >
                <span class="mt-1 h-9 w-1 shrink-0 rounded-full" style:background-color={annotation.color || '#facc15'}></span>
                <span class="min-w-0 flex-1">
                  <span class="block max-h-[4.5rem] overflow-hidden text-sm leading-6">{annotation.text}</span>
                  {#if annotation.noteText?.trim()}
                    <span class="mt-1 block rounded bg-current/5 px-2 py-1 text-xs leading-5 opacity-90">{annotation.noteText}</span>
                  {/if}
                  <span class="mt-1 block text-xs opacity-70">
                    {annotation.chapterTitle || t('Position {position}', {position: annotation.startCharacter})} · {t(`style_${annotation.style || 'highlight'}`)}
                  </span>
                </span>
              </button>
              <div class="mt-1 flex justify-end gap-1">
                {#if onAnnotationEdit}
                  <button
                      type="button"
                      class="flex h-8 items-center gap-1.5 rounded-xl px-3 text-xs text-current/80 transition hover:bg-current/10"
                      onclick={() => onAnnotationEdit?.(annotation)}
                  >
                    <Fa icon={faPen}/>
                    {t('Edit')}
                  </button>
                {/if}
                <button
                    type="button"
                    class="flex h-8 items-center gap-2 rounded-xl px-3 text-xs text-current/70 transition hover:bg-red-500/15 hover:text-red-500 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-red-400/70"
                    aria-label={t('Delete highlight')}
                    onclick={() => onAnnotationDelete(annotation)}
                >
                  <Fa icon={faTrashCan}/>
                  {t('Delete')}
                </button>
              </div>
            </li>
          {/each}
        </ol>
      </section>
    {/if}
  </div>
</aside>

{#snippet tocRows(entries: TocEntry[], prefix: string)}
  {#each entries as entry, index (`${prefix}${index}`)}
    {@const path = `${prefix}${index}`}
    {@const label = entry.title || entry.reference || t('Chapter {number}', {number: index + 1})}
    {@const reference = entry.reference}
    {@const isExpanded = expandedEntries.includes(path)}
    <li>
      <div class="navigation-row">
        {#if reference}
          <button type="button" class="navigation-chapter"
              aria-current={path === currentTocPath ? 'location' : undefined}
              onclick={() => goToTocEntry(reference)}>
            <span class="block text-sm font-medium">{label}</span>
            {#if !entry.children?.length}<Fa icon={faChevronRight}/>{/if}
            {#if path === currentTocPath}<span class="sr-only">{t('Current chapter')}</span>{/if}
          </button>
        {:else}
          <span class="navigation-chapter text-sm font-medium">{label}</span>
        {/if}
        {#if entry.children?.length}
          <button type="button" class="navigation-toggle" aria-expanded={isExpanded}
              aria-label={t(isExpanded ? 'Collapse {chapter}' : 'Expand {chapter}', {chapter: label})}
              onclick={() => toggleEntry(path)}>
            <Fa icon={isExpanded ? faChevronDown : faChevronRight}/>
          </button>
        {/if}
      </div>
      {#if entry.children?.length && isExpanded}
        <ol class="navigation-children">{@render tocRows(entry.children, `${path}.`)}</ol>
      {/if}
    </li>
  {/each}
{/snippet}

<style>
  .komelia-navigation-scrim { position: fixed; inset: 0; z-index: 55; background: rgb(3 9 17 / 40%); border: 0; touch-action: none; }
  .komelia-navigation-sheet { position: fixed; inset-inline: 0; bottom: 0; z-index: 60; height: min(75dvh, 570px); width: 100%; max-width: 600px; margin-inline: auto; overscroll-behavior: contain; padding-bottom: max(var(--komelia-ime-bottom, 0px), var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px))); }
  @media (min-width: 840px) { .komelia-navigation-sheet { inset-inline: auto 16px; top: 16px; bottom: 16px; height: calc(100dvh - 32px); width: 380px; } }
  .navigation-header { display: flex; align-items: center; justify-content: space-between; min-height: 48px; padding-inline: 26px 8px; }
  .navigation-header h2 { font-size: 22px; font-weight: 600; }
  .navigation-header > button { display: grid; place-items: center; width: 48px; height: 48px; }
  .navigation-mode { position: relative; display: inline-flex; align-items: center; }
  .navigation-mode select { appearance: none; background: transparent; border: 0; min-height: 48px; max-width: 260px; padding: 0 24px 0 0; font: inherit; }
  .navigation-mode option { color: #13283e; background: #f4f7fb; }
  .navigation-mode :global(svg) { pointer-events: none; position: absolute; right: 0; width: 12px; height: 12px; opacity: .7; }
  .navigation-summary { display: flex; gap: 8px; align-items: center; margin-top: 4px; padding: 0 26px; font-size: 12px; line-height: 18px; }
  @media (min-width: 840px) { .navigation-summary { padding-bottom: 6px; } }
  .navigation-summary > span:first-child { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .navigation-summary > span:last-child { flex: none; }
  .navigation-body { padding: 0 26px; }
  .navigation-chapters { overflow-x: hidden; }
  .navigation-chapters > li { border-bottom: 1px solid rgb(176 211 242 / 17%); }
  .navigation-chapter { display: flex; width: calc(100% + 24px); margin-inline: -12px; min-height: 48px; align-items: center; justify-content: space-between; gap: 12px; padding: 8px 12px; border-radius: 10px; text-align: left; }
  .navigation-chapter[aria-current="location"] { color: #70d9ff !important; background: #18384c !important; border-left: 3px solid #70d9ff !important; padding-left: 9px; }
  .navigation-chapter :global(svg) { flex: none; width: 16px; height: 16px; }
  .navigation-row { display: flex; align-items: center; }
  .navigation-row .navigation-chapter { flex: 1; width: auto; min-width: 0; margin: 0; padding-inline: 0; overflow-wrap: anywhere; }
  .navigation-row .navigation-chapter > span { min-width: 0; overflow-wrap: anywhere; }
  .navigation-row .navigation-chapter[aria-current="location"] { padding-inline-start: 9px; }
  .navigation-toggle { display: grid; flex: none; place-items: center; width: 48px; height: 48px; }
  .navigation-toggle :global(svg) { width: 16px; height: 16px; }
  .navigation-children { margin-inline-start: 16px; }
  :global([data-komelia-theme="LIGHT"]) .navigation-chapter[aria-current="location"] { color: #00638d !important; background: #dceef7 !important; }
</style>

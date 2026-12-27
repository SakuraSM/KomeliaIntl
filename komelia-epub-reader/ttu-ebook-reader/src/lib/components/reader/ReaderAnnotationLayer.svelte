<script lang="ts">
  import {tick} from 'svelte';
  import type {Section} from '$lib/data/books-db';
  import type {ReaderAnnotation} from '$lib/data/reader-annotation';
  import {
    clearReaderMarks,
    renderReaderMarks,
    type ReaderSearchResult
  } from '$lib/functions/reader-interactions';
  import {applyChineseConversionToRoot, type ChineseConversionMode} from '../../../../../shared/chinese-convert.mjs';

  interface Props {
    annotations: ReaderAnnotation[];
    activeSearchResult?: ReaderSearchResult;
    sectionData?: Section[];
    htmlContent: string;
    isPaginated: boolean;
    chineseConversion?: ChineseConversionMode;
    focusAnnotationId?: string | null;
    onFocusAnnotationHandled?: () => void;
  }

  let {
    annotations,
    activeSearchResult,
    sectionData,
    htmlContent,
    isPaginated,
    chineseConversion = 'none',
    focusAnnotationId = null,
    onFocusAnnotationHandled,
  }: Props = $props();

  $effect(() => {
    const currentAnnotations = annotations;
    const currentSearch = activeSearchResult;
    const currentSections = sectionData;
    htmlContent;
    isPaginated;
    const currentConversion = chineseConversion;
    const currentFocusId = focusAnnotationId;

    let disposed = false;
    let applying = false;
    let rafId: number | undefined;
    let observer: MutationObserver | undefined;

    const applyMarks = () => {
      if (disposed || applying) return;
      const container = document.querySelector('.book-content');
      if (!container) return;

      applying = true;
      observer?.disconnect();
      try {
        if (currentConversion !== 'none') {
          clearReaderMarks(container);
        }
        applyChineseConversionToRoot(container, currentConversion);
        renderReaderMarks(
          container,
          currentAnnotations,
          currentSearch,
          currentSections
        );
        if (currentFocusId) {
          const mark = Array.from(container.querySelectorAll<HTMLElement>('[data-reader-mark-id]'))
            .find((el) => el.dataset.readerMarkId === currentFocusId);
          if (mark) {
            if (!container.querySelector('.book-content-container')) {
              const rect = mark.getBoundingClientRect();
              if (
                rect.top < 80 ||
                rect.bottom > window.innerHeight - 60 ||
                rect.left < 0 ||
                rect.right > window.innerWidth
              ) {
                mark.scrollIntoView?.({block: 'center', inline: 'center'});
              }
            }
            onFocusAnnotationHandled?.();
          }
        }
      } finally {
        applying = false;
        if (!disposed && observer) {
          observer.observe(container, {childList: true, subtree: true});
        }
      }
    };

    const attachAndApply = () => {
      rafId = undefined;
      if (disposed) return;
      const container = document.querySelector('.book-content');
      if (!container) {
        rafId = window.requestAnimationFrame(attachAndApply);
        return;
      }
      if (!observer) {
        observer = new MutationObserver(() => {
          if (rafId === undefined) {
            rafId = window.requestAnimationFrame(() => {
              rafId = undefined;
              applyMarks();
            });
          }
        });
      }
      applyMarks();
    };

    void tick().then(attachAndApply);

    return () => {
      disposed = true;
      if (rafId !== undefined) window.cancelAnimationFrame(rafId);
      observer?.disconnect();
    };
  });
</script>

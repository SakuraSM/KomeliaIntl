<script lang="ts">
  import {tick} from 'svelte';
  import type {SectionWithProgress} from '$lib/components/book-reader/book-toc/book-toc';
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
    sectionData?: SectionWithProgress[];
    htmlContent: string;
    exploredCharCount: number;
    chineseConversion?: ChineseConversionMode;
    focusAnnotationId?: string | null;
    onFocusAnnotationHandled?: () => void;
  }

  let {
    annotations,
    activeSearchResult,
    sectionData,
    htmlContent,
    exploredCharCount,
    chineseConversion = 'none',
    focusAnnotationId = null,
    onFocusAnnotationHandled,
  }: Props = $props();

  $effect(() => {
    const currentAnnotations = annotations;
    const currentSearch = activeSearchResult;
    const currentSections = sectionData;
    htmlContent;
    exploredCharCount;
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
        clearReaderMarks(container);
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
      if (disposed) return;
      const container = document.querySelector('.book-content');
      if (!container) {
        rafId = window.requestAnimationFrame(attachAndApply);
        return;
      }
      if (!observer) {
        observer = new MutationObserver(() => {
          applyMarks();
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

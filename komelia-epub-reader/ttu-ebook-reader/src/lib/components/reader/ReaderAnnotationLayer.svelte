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
  }

  let {
    annotations,
    activeSearchResult,
    sectionData,
    htmlContent,
    exploredCharCount,
    chineseConversion = 'none',
  }: Props = $props();

  $effect(() => {
    htmlContent;
    exploredCharCount;
    annotations;
    activeSearchResult;
    sectionData;
    chineseConversion;

    tick().then(() => {
      const container = document.querySelector('.book-content');
      if (container) {
        clearReaderMarks(container);
        applyChineseConversionToRoot(container, chineseConversion);
      }
      renderReaderMarks(
        container,
        annotations,
        activeSearchResult,
        sectionData
      );
    });
  });
</script>

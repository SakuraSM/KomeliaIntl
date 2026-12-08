<script lang="ts">
  import {faBookmark, faCopy, faHighlighter, faImage, faPen, faXmark} from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import type {ReaderAnnotationStyle} from '$lib/data/reader-annotation';
  import type {SelectionToolbarState} from '$lib/functions/reader-interactions';
  import {t} from '$lib/i18n';
  import {ANNOTATION_COLORS, ANNOTATION_STYLES} from '../../../../../shared/annotation-utils.mjs';

  interface Props {
    selection: SelectionToolbarState;
    selectedColor: string;
    selectedStyle: ReaderAnnotationStyle;
    onSelectColor: (color: string) => void;
    onSelectStyle: (style: ReaderAnnotationStyle) => void;
    onHighlight: () => void;
    onWriteNote: () => void;
    onQuoteCard: () => void;
    onBookmark: () => void;
    onCopy: () => void;
    onCancel: () => void;
  }

  let {
    selection,
    selectedColor,
    selectedStyle,
    onSelectColor,
    onSelectStyle,
    onHighlight,
    onWriteNote,
    onQuoteCard,
    onBookmark,
    onCopy,
    onCancel
  }: Props = $props();

  const TOOLBAR_WIDTH = 332;
  const TOOLBAR_HEIGHT = 96;
  const TOOLBAR_OFFSET = 12;

  let left = $derived(
    Math.max(8, Math.min(window.innerWidth - TOOLBAR_WIDTH - 8, selection.rect.left + selection.rect.width / 2 - TOOLBAR_WIDTH / 2))
  );
  let top = $derived(
    selection.rect.top > TOOLBAR_HEIGHT + TOOLBAR_OFFSET + 16
      ? Math.max(8, selection.rect.top - TOOLBAR_HEIGHT - TOOLBAR_OFFSET)
      : Math.min(window.innerHeight - TOOLBAR_HEIGHT - 12, selection.rect.bottom + TOOLBAR_OFFSET)
  );
</script>

<div
    data-komelia-study-ui
    class="writing-horizontal-tb fixed z-[70] flex w-[332px] flex-col gap-1.5 rounded-2xl bg-slate-950/92 p-2 text-white shadow-2xl shadow-black/40 backdrop-blur-md"
    style:left={`${left}px`}
    style:top={`${top}px`}
    role="toolbar"
    aria-label={t('Selection actions')}
>
  <div class="flex items-center justify-between gap-2 px-1">
    <div class="flex items-center gap-1.5">
      {#each ANNOTATION_COLORS as swatch (swatch.value)}
        <button
            type="button"
            class="h-6 w-6 rounded-full border-2 transition hover:scale-110 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/80"
            class:border-white={selectedColor === swatch.value}
            class:border-transparent={selectedColor !== swatch.value}
            style:background-color={swatch.value}
            aria-label={swatch.label}
            aria-pressed={selectedColor === swatch.value}
            onclick={() => onSelectColor(swatch.value)}
        ></button>
      {/each}
    </div>
    <div class="flex items-center gap-1 rounded-full bg-white/10 p-0.5 text-[11px]">
      {#each ANNOTATION_STYLES as styleOption (styleOption)}
        <button
            type="button"
            class="rounded-full px-2 py-0.5 transition"
            class:bg-white={selectedStyle === styleOption}
            class:text-slate-950={selectedStyle === styleOption}
            class:font-semibold={selectedStyle === styleOption}
            onclick={() => onSelectStyle(styleOption)}
        >
          {t(`style_${styleOption}`)}
        </button>
      {/each}
    </div>
  </div>

  <div class="flex items-center gap-1">
    <button
        type="button"
        class="flex h-9 min-w-0 flex-1 items-center justify-center gap-1 rounded-full px-2 text-xs font-medium transition hover:bg-white/10 active:scale-95"
        title={t('Highlight')}
        onclick={onHighlight}
    >
      <Fa icon={faHighlighter}/>
      <span>{t('Highlight')}</span>
    </button>
    <button
        type="button"
        class="flex h-9 min-w-0 flex-1 items-center justify-center gap-1 rounded-full px-2 text-xs font-medium transition hover:bg-white/10 active:scale-95"
        title={t('Write Note')}
        onclick={onWriteNote}
    >
      <Fa icon={faPen}/>
      <span>{t('Note')}</span>
    </button>
    <button
        type="button"
        class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition hover:bg-white/10 active:scale-95"
        title={t('Quote Card')}
        aria-label={t('Quote Card')}
        onclick={onQuoteCard}
    >
      <Fa icon={faImage}/>
    </button>
    <button
        type="button"
        class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition hover:bg-white/10 active:scale-95"
        title={t('Copy')}
        aria-label={t('Copy selected text')}
        onclick={onCopy}
    >
      <Fa icon={faCopy}/>
    </button>
    <button
        type="button"
        class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition hover:bg-white/10 active:scale-95"
        title={t('Bookmark')}
        aria-label={t('Create bookmark from selected text')}
        onclick={onBookmark}
    >
      <Fa icon={faBookmark}/>
    </button>
    <button
        type="button"
        class="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition hover:bg-white/10 active:scale-95"
        title={t('Cancel selection')}
        aria-label={t('Cancel selection')}
        onclick={onCancel}
    >
      <Fa icon={faXmark}/>
    </button>
  </div>
</div>

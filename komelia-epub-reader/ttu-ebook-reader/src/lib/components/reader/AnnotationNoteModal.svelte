<script lang="ts">
  import {faCopy, faDownload, faImage, faTrashCan, faXmark} from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import type {ReaderAnnotation, ReaderAnnotationStyle} from '$lib/data/reader-annotation';
  import {t} from '$lib/i18n';
  import {ANNOTATION_COLORS, ANNOTATION_STYLES, renderQuoteCardDataUrl} from '../../../../../shared/annotation-utils.mjs';

  interface Props {
    annotation: ReaderAnnotation;
    isNew: boolean;
    bookTitle: string;
    cardTheme?: 'light' | 'sepia' | 'dark';
    initialShowCard?: boolean;
    onSave: (patch: {noteText: string; color: string; style: ReaderAnnotationStyle}) => void;
    onDelete?: () => void;
    onCopyQuote: (text: string) => void;
    onClose: () => void;
  }

  let {
    annotation,
    isNew,
    bookTitle,
    cardTheme = 'light',
    initialShowCard = false,
    onSave,
    onDelete,
    onCopyQuote,
    onClose
  }: Props = $props();

  let noteText = $state(annotation.noteText || '');
  let selectedColor = $state(annotation.color || '#facc15');
  let selectedStyle: ReaderAnnotationStyle = $state(annotation.style || 'highlight');
  let showQuoteCard = $state(initialShowCard);

  let quoteCardUrl = $derived(
    showQuoteCard
      ? renderQuoteCardDataUrl({
          quote: annotation.text,
          note: noteText,
          bookTitle,
          chapterTitle: annotation.chapterTitle || '',
          theme: cardTheme,
        })
      : ''
  );

  function downloadQuoteCard() {
    if (!quoteCardUrl) return;
    const link = document.createElement('a');
    link.href = quoteCardUrl;
    link.download = `${(bookTitle || 'quote').slice(0, 24)}-card.png`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  }
</script>

<div
    data-komelia-chrome
    data-komelia-popup
    data-komelia-study-ui
    class="writing-horizontal-tb fixed inset-0 z-[80] flex items-end justify-center bg-black/50 p-3 sm:items-center"
    role="dialog"
    aria-modal="true"
    aria-label={t('Highlight & Note')}
>
  <div class="flex max-h-[88dvh] w-full max-w-lg flex-col gap-3 overflow-y-auto rounded-2xl bg-slate-900 p-4 text-slate-100 shadow-2xl">
    <header class="flex items-center justify-between">
      <h3 class="text-base font-semibold">{t(isNew ? 'Add Note' : 'Edit Note')}</h3>
      <button type="button" class="grid h-9 w-9 place-items-center rounded-full hover:bg-white/10" aria-label={t('Close')} onclick={onClose}>
        <Fa icon={faXmark}/>
      </button>
    </header>

    <blockquote class="max-h-28 overflow-y-auto rounded-xl border-l-4 bg-white/5 px-3 py-2 text-sm leading-6 text-slate-200" style:border-color={selectedColor}>
      {annotation.text}
    </blockquote>

    <div class="flex flex-wrap items-center justify-between gap-2">
      <div class="flex items-center gap-2">
        {#each ANNOTATION_COLORS as swatch (swatch.value)}
          <button
              type="button"
              class="h-7 w-7 rounded-full border-2 transition hover:scale-110"
              class:border-white={selectedColor === swatch.value}
              class:border-transparent={selectedColor !== swatch.value}
              style:background-color={swatch.value}
              aria-label={swatch.label}
              onclick={() => (selectedColor = swatch.value)}
          ></button>
        {/each}
      </div>
      <div class="flex items-center gap-1 rounded-full bg-white/10 p-0.5 text-xs">
        {#each ANNOTATION_STYLES as styleOption (styleOption)}
          <button
              type="button"
              class="rounded-full px-2.5 py-1 transition"
              class:bg-white={selectedStyle === styleOption}
              class:text-slate-950={selectedStyle === styleOption}
              class:font-semibold={selectedStyle === styleOption}
              onclick={() => (selectedStyle = styleOption)}
          >
            {t(`style_${styleOption}`)}
          </button>
        {/each}
      </div>
    </div>

    <textarea
        bind:value={noteText}
        rows={3}
        placeholder={t('Write your note...')}
        class="w-full rounded-xl border border-white/15 bg-slate-950/60 p-3 text-sm text-white outline-none focus:border-sky-400"
    ></textarea>

    {#if showQuoteCard && quoteCardUrl}
      <div class="flex flex-col items-center gap-2 rounded-xl bg-black/25 p-2">
        <img src={quoteCardUrl} alt={t('Quote Card')} class="max-h-60 rounded-lg shadow-lg"/>
        <button
            type="button"
            class="flex items-center gap-1.5 rounded-full bg-white/12 px-3 py-1.5 text-xs font-medium hover:bg-white/20"
            onclick={downloadQuoteCard}
        >
          <Fa icon={faDownload}/>
          <span>{t('Download Quote Card')}</span>
        </button>
      </div>
    {/if}

    <footer class="flex flex-wrap items-center justify-between gap-2 pt-1">
      <div class="flex items-center gap-1.5">
        <button
            type="button"
            class="flex h-9 items-center gap-1.5 rounded-xl px-3 text-xs hover:bg-white/10"
            onclick={() => (showQuoteCard = !showQuoteCard)}
        >
          <Fa icon={faImage}/>
          <span>{t('Quote Card')}</span>
        </button>
        <button
            type="button"
            class="flex h-9 items-center gap-1.5 rounded-xl px-3 text-xs hover:bg-white/10"
            onclick={() => onCopyQuote(annotation.text)}
        >
          <Fa icon={faCopy}/>
          <span>{t('Copy')}</span>
        </button>
        {#if !isNew && onDelete}
          <button
              type="button"
              class="flex h-9 items-center gap-1.5 rounded-xl px-3 text-xs text-red-400 hover:bg-red-500/15"
              onclick={onDelete}
          >
            <Fa icon={faTrashCan}/>
            <span>{t('Delete')}</span>
          </button>
        {/if}
      </div>
      <div class="flex items-center gap-2">
        <button type="button" class="h-9 rounded-xl px-3 text-xs text-slate-300 hover:bg-white/10" onclick={onClose}>
          {t('Cancel')}
        </button>
        <button
            type="button"
            class="h-9 rounded-xl bg-sky-500 px-4 text-xs font-semibold text-slate-950 hover:bg-sky-400"
            onclick={() => onSave({noteText: noteText.trim(), color: selectedColor, style: selectedStyle})}
        >
          {t('Save')}
        </button>
      </div>
    </footer>
  </div>
</div>

<script lang="ts">
  import {onMount} from 'svelte';
  import {
    faCheck,
    faCopy,
    faDownload,
    faShareNodes,
    faTrashCan,
    faXmark,
  } from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import type {ReaderAnnotation, ReaderAnnotationStyle} from '$lib/data/reader-annotation';
  import {t} from '$lib/i18n';
  import '../../../../../shared/note-modal.css';
  import {
    ANNOTATION_COLORS,
    ANNOTATION_STYLES,
    QUOTE_CARD_THEMES,
    renderQuoteCardDataUrl,
    renderQuoteCardToCanvas,
    type QuoteCardTheme,
  } from '../../../../../shared/annotation-utils.mjs';

  type ModalTab = 'note' | 'card';

  const TAB_NOTE: ModalTab = 'note';
  const TAB_CARD: ModalTab = 'card';

  const CARD_THEME_LABELS: Record<QuoteCardTheme, string> = {
    light: 'Light Paper',
    sepia: 'Warm Paper',
    dark: 'Ink Dark',
  };

  interface Props {
    annotation: ReaderAnnotation;
    busy?: boolean;
    isNew: boolean;
    bookTitle: string;
    cardTheme?: QuoteCardTheme;
    initialShowCard?: boolean;
    onSave: (patch: {noteText: string; color: string; style: ReaderAnnotationStyle}) => void;
    onDelete?: () => void;
    onCopyQuote: (text: string) => void;
    onShareImage: (dataUrl: string, fileName: string) => void;
    onSaveImage: (dataUrl: string, fileName: string) => void;
    onClose: () => void;
  }

  let {
    annotation,
    isNew,
    bookTitle,
    cardTheme = 'light',
    busy = false,
    initialShowCard = false,
    onSave,
    onDelete,
    onCopyQuote,
    onShareImage,
    onSaveImage,
    onClose,
  }: Props = $props();

  let noteText = $state(annotation.noteText || '');
  let selectedColor = $state(annotation.color || '#facc15');
  let selectedStyle: ReaderAnnotationStyle = $state(annotation.style || 'highlight');
  let activeTab: ModalTab = $state(initialShowCard ? TAB_CARD : TAB_NOTE);
  let selectedCardTheme: QuoteCardTheme = $state(cardTheme);

  let dialogRef: HTMLElement | undefined = $state();
  let textareaRef: HTMLTextAreaElement | undefined = $state();
  let previewCanvas: HTMLCanvasElement | undefined = $state();
  let cardAspectHeight = $state(460);

  const safeFileName = $derived(
    `${(bookTitle || 'quote').trim().replace(/[\\/:*?"<>|]+/g, '_').slice(0, 28) || 'quote'}-card.png`,
  );

  onMount(() => {
    const previouslyFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    requestAnimationFrame(() => {
      if (activeTab === TAB_NOTE && textareaRef) {
        textareaRef.focus({preventScroll: true});
      } else {
        const firstFocusable = dialogRef?.querySelector<HTMLElement>('button:not([disabled])');
        firstFocusable?.focus({preventScroll: true});
      }
    });
    return () => {
      previouslyFocused?.focus?.({preventScroll: true});
    };
  });

  $effect(() => {
    if (activeTab !== TAB_CARD || !previewCanvas) return;
    const quote = annotation.text;
    const note = noteText;
    const title = bookTitle;
    const chapterTitle = annotation.chapterTitle || '';
    const theme = selectedCardTheme;
    const accentColor = selectedColor;
    const frameId = requestAnimationFrame(() => {
      const dims = renderQuoteCardToCanvas(previewCanvas, {
        quote,
        note,
        bookTitle: title,
        chapterTitle,
        theme,
        accentColor,
      });
      if (dims?.height) {
        cardAspectHeight = dims.height;
      }
    });
    return () => cancelAnimationFrame(frameId);
  });

  function buildExportDataUrl(): string {
    if (activeTab === TAB_CARD && previewCanvas) {
      const dims = renderQuoteCardToCanvas(previewCanvas, {
        quote: annotation.text,
        note: noteText,
        bookTitle,
        chapterTitle: annotation.chapterTitle || '',
        theme: selectedCardTheme,
        accentColor: selectedColor,
      });
      if (dims) {
        return previewCanvas.toDataURL('image/png');
      }
    }
    return renderQuoteCardDataUrl({
      quote: annotation.text,
      note: noteText,
      bookTitle,
      chapterTitle: annotation.chapterTitle || '',
      theme: selectedCardTheme,
      accentColor: selectedColor,
    });
  }

  function handleShareClick() {
    const dataUrl = buildExportDataUrl();
    if (dataUrl) {
      onShareImage(dataUrl, safeFileName);
    }
  }

  function handleSaveImageClick() {
    const dataUrl = buildExportDataUrl();
    if (dataUrl) {
      onSaveImage(dataUrl, safeFileName);
    }
  }

  function handleDialogKeydown(event: KeyboardEvent) {
    event.stopPropagation();
    if (event.key === 'Escape') {
      event.preventDefault();
      onClose();
      return;
    }
    if (event.key !== 'Tab' || !dialogRef) return;
    const focusables = Array.from(
      dialogRef.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])',
      ),
    ).filter((el) => el.offsetParent !== null);
    if (!focusables.length) return;
    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }
</script>

<!-- svelte-ignore a11y_no_noninteractive_element_interactions -->
<div
    class="komelia-note-overlay"
    data-komelia-study-ui
    role="presentation"
    onpointerdown={(event) => event.stopPropagation()}
    ontouchstart={(event) => event.stopPropagation()}
    ontouchmove={(event) => event.stopPropagation()}
    ontouchend={(event) => event.stopPropagation()}
    onclick={(event) => {
      event.stopPropagation();
      if (event.target === event.currentTarget) onClose();
    }}
>
  <section
      inert={busy}
      aria-busy={busy}
      bind:this={dialogRef}
      class="komelia-note-card"
      class:is-dark={cardTheme === 'dark'}
      class:is-sepia={cardTheme === 'sepia'}
      role="dialog"
      aria-modal="true"
      aria-label={t(isNew ? 'Add Note' : 'Edit Note')}
      onkeydown={handleDialogKeydown}
      onclick={(event) => event.stopPropagation()}
  >
    <header class="komelia-note-header">
      <div class="komelia-note-tabs" role="tablist" aria-label={t('Highlight & Note')}>
        <button
            type="button"
            role="tab"
            class="komelia-note-tab"
            class:is-active={activeTab === TAB_NOTE}
            aria-selected={activeTab === TAB_NOTE}
            onclick={() => (activeTab = TAB_NOTE)}
        >
          {t('Note')}
        </button>
        <button
            type="button"
            role="tab"
            class="komelia-note-tab"
            class:is-active={activeTab === TAB_CARD}
            aria-selected={activeTab === TAB_CARD}
            onclick={() => {
              if (document.activeElement === textareaRef) textareaRef?.blur();
              activeTab = TAB_CARD;
            }}
        >
          {t('Quote Card')}
        </button>
      </div>

      <button
          type="button"
          class="komelia-note-close"
          aria-label={t('Close')}
          onclick={onClose}
      >
        <Fa icon={faXmark}/>
      </button>
    </header>

    <div class="komelia-note-body">
      {#if activeTab === TAB_NOTE}
        <div class="komelia-note-quote-box">
          <span class="komelia-note-quote-bar" style:background-color={selectedColor}></span>
          <p class="komelia-note-quote-text">{annotation.text}</p>
          <button
              type="button"
              class="komelia-note-quote-copy"
              aria-label={t('Copy Quote')}
              title={t('Copy Quote')}
              onclick={() => onCopyQuote(annotation.text)}
          >
            <Fa icon={faCopy}/>
          </button>
        </div>

        <div class="komelia-note-style-controls">
          <div class="komelia-note-swatch-row">
            {#each ANNOTATION_COLORS as swatch (swatch.value)}
              {@const isSelected = selectedColor.toLowerCase() === swatch.value.toLowerCase()}
              <button
                  type="button"
                  class="komelia-note-swatch"
                  class:is-selected={isSelected}
                  style:background-color={swatch.value}
                  aria-label={swatch.label}
                  aria-pressed={isSelected}
                  onclick={() => (selectedColor = swatch.value)}
              >
                {#if isSelected}
                  <Fa icon={faCheck} size="xs"/>
                {/if}
              </button>
            {/each}
          </div>

          <div class="komelia-note-segment-track">
            {#each ANNOTATION_STYLES as styleOption (styleOption)}
              {@const isStyleActive = selectedStyle === styleOption}
              <button
                  type="button"
                  class="komelia-note-segment-btn"
                  class:is-selected={isStyleActive}
                  aria-pressed={isStyleActive}
                  onclick={() => (selectedStyle = styleOption)}
              >
                {t(`style_${styleOption}`)}
              </button>
            {/each}
          </div>
        </div>

        <div class="komelia-note-field-group">
          <label class="komelia-note-field-label" for="komelia-ttu-note-input">
            {t('Note Content')}
          </label>
          <textarea
              id="komelia-ttu-note-input"
              bind:this={textareaRef}
              bind:value={noteText}
              rows={4}
              placeholder={t('Write your note...')}
              class="komelia-note-textarea"
          ></textarea>
        </div>
      {:else}
        <div class="komelia-note-card-preview-frame">
          <canvas
              bind:this={previewCanvas}
              class="komelia-note-card-canvas"
              style:aspect-ratio={`720 / ${cardAspectHeight}`}
              aria-label={t('Quote Card')}
          ></canvas>
        </div>

        <div class="komelia-note-card-toolbar">
          <div class="komelia-note-segment-track" role="group" aria-label={t('Card Style')}>
            {#each QUOTE_CARD_THEMES as themeOption (themeOption)}
              {@const activeTheme = selectedCardTheme === themeOption}
              <button
                  type="button"
                  class="komelia-note-segment-btn"
                  class:is-selected={activeTheme}
                  aria-pressed={activeTheme}
                  onclick={() => (selectedCardTheme = themeOption)}
              >
                {t(CARD_THEME_LABELS[themeOption])}
              </button>
            {/each}
          </div>

          <div class="komelia-note-card-share-actions">
            <button type="button" class="komelia-note-btn-secondary" onclick={handleSaveImageClick}>
              <Fa icon={faDownload}/>
              <span>{t('Save Image')}</span>
            </button>
            <button type="button" class="komelia-note-btn-primary" onclick={handleShareClick}>
              <Fa icon={faShareNodes}/>
              <span>{t('Share Image')}</span>
            </button>
          </div>
        </div>
      {/if}
    </div>

    <footer class="komelia-note-footer">
      <div class="komelia-note-footer-left">
        {#if !isNew && onDelete}
          <button
              type="button"
              class="komelia-note-icon-btn is-danger"
              aria-label={t('Delete')}
              title={t('Delete')}
              onclick={onDelete}
          >
            <Fa icon={faTrashCan}/>
          </button>
        {/if}
        {#if activeTab === TAB_NOTE}
          <button
              type="button"
              class="komelia-note-icon-btn"
              aria-label={t('Share Image')}
              title={t('Share Image')}
              onclick={handleShareClick}
          >
            <Fa icon={faShareNodes}/>
          </button>
        {/if}
      </div>

      <div class="komelia-note-footer-right">
        <button type="button" class="komelia-note-btn-ghost" onclick={onClose}>
          {t('Cancel')}
        </button>
        <button
            type="button"
            class="komelia-note-btn-primary"
            onclick={() => onSave({noteText: noteText.trim(), color: selectedColor, style: selectedStyle})}
        >
          {t('Save')}
        </button>
      </div>
    </footer>
  </section>
</div>

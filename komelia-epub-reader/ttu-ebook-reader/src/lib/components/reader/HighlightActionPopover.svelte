<script lang="ts">
  import {faCheck, faCopy, faImage, faPen, faTrashCan} from '@fortawesome/free-solid-svg-icons';
  import Fa from 'svelte-fa';
  import type {ReaderAnnotation, ReaderAnnotationStyle} from '$lib/data/reader-annotation';
  import {t} from '$lib/i18n';
  import '../../../../../shared/note-modal.css';
  import {
    ANNOTATION_COLORS,
    ANNOTATION_STYLES,
    computeFloatingPopoverPosition,
    type QuoteCardTheme,
  } from '../../../../../shared/annotation-utils.mjs';

  interface AnchorRect {
    left: number;
    top: number;
    right: number;
    bottom: number;
    width: number;
    height: number;
  }

  interface Props {
    annotation: ReaderAnnotation;
    anchorRect: AnchorRect;
    cardTheme?: QuoteCardTheme;
    onQuickUpdate: (patch: {color?: string; style?: ReaderAnnotationStyle}) => void;
    onWriteNote: () => void;
    onQuoteCard: () => void;
    onCopy: () => void;
    onDelete: () => void;
    onClose: () => void;
  }

  let {
    annotation,
    anchorRect,
    cardTheme = 'light',
    onQuickUpdate,
    onWriteNote,
    onQuoteCard,
    onCopy,
    onDelete,
    onClose,
  }: Props = $props();

  function getSafeAreaInsets(): {safeTop: number; safeBottom: number} {
    if (typeof document === 'undefined') return {safeTop: 0, safeBottom: 0};
    const styles = getComputedStyle(document.documentElement);
    return {
      safeTop: Number.parseFloat(styles.getPropertyValue('--komelia-safe-top')) || 0,
      safeBottom: Number.parseFloat(styles.getPropertyValue('--komelia-safe-bottom')) || 0,
    };
  }

  function stopEvent(event: Event): void {
    event.stopPropagation();
  }

  let hasNote = $derived(Boolean(annotation.noteText?.trim()));
  let position = $derived.by(() => {
    const {safeTop, safeBottom} = getSafeAreaInsets();
    return computeFloatingPopoverPosition({
      anchorRect,
      viewportWidth: window.innerWidth,
      viewportHeight: window.innerHeight,
      popoverWidth: Math.min(336, Math.max(240, window.innerWidth - 24)),
      popoverHeight: hasNote ? 220 : 148,
      safeTop,
      safeBottom,
      margin: 12,
      gap: 12,
    });
  });
</script>

<button
    type="button"
    class="komelia-mark-popover-backdrop"
    aria-label={t('Close')}
    data-komelia-study-ui
    onpointerdown={stopEvent}
    ontouchstart={stopEvent}
    ontouchmove={stopEvent}
    ontouchend={stopEvent}
    onclick={(event) => {
      event.stopPropagation();
      onClose();
    }}
></button>

<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_noninteractive_element_interactions -->
<div
    class="komelia-mark-popover"
    class:is-dark={cardTheme === 'dark'}
    class:is-sepia={cardTheme === 'sepia'}
    style:left={`${position.left}px`}
    style:top={`${position.top}px`}
    data-komelia-study-ui
    role="dialog"
    aria-label={t('Highlight actions')}
    tabindex="-1"
    onpointerdown={stopEvent}
    ontouchstart={stopEvent}
    ontouchmove={stopEvent}
    ontouchend={stopEvent}
    onclick={stopEvent}
>
  {#if hasNote}
    <button
        type="button"
        class="komelia-mark-popover-note"
        onclick={onWriteNote}
    >
      <span class="komelia-note-quote-bar" style:background-color={annotation.color || '#facc15'}></span>
      <p class="komelia-mark-popover-note-text">{annotation.noteText}</p>
    </button>
  {/if}

  <div class="komelia-note-style-controls">
    <div class="komelia-note-swatch-row">
      {#each ANNOTATION_COLORS as swatch (swatch.value)}
        {@const isSelected = (annotation.color || '#facc15').toLowerCase() === swatch.value.toLowerCase()}
        <button
            type="button"
            class="komelia-note-swatch"
            class:is-selected={isSelected}
            style:background-color={swatch.value}
            aria-label={swatch.label}
            aria-pressed={isSelected}
            onclick={() => onQuickUpdate({color: swatch.value})}
        >
          {#if isSelected}
            <Fa icon={faCheck} size="xs"/>
          {/if}
        </button>
      {/each}
    </div>

    <div class="komelia-note-segment-track">
      {#each ANNOTATION_STYLES as styleOption (styleOption)}
        {@const isStyleActive = (annotation.style || 'highlight') === styleOption}
        <button
            type="button"
            class="komelia-note-segment-btn"
            class:is-selected={isStyleActive}
            aria-pressed={isStyleActive}
            onclick={() => onQuickUpdate({style: styleOption as ReaderAnnotationStyle})}
        >
          {t(`style_${styleOption}`)}
        </button>
      {/each}
    </div>
  </div>

  <div class="komelia-mark-popover-actions">
    <button
        type="button"
        class="komelia-mark-popover-action is-primary"
        onclick={onWriteNote}
    >
      <Fa icon={faPen}/>
      <span>{hasNote ? t('Edit Note') : t('Write Note')}</span>
    </button>
    <button
        type="button"
        class="komelia-mark-popover-action is-icon"
        aria-label={t('Quote Card')}
        title={t('Quote Card')}
        onclick={onQuoteCard}
    >
      <Fa icon={faImage}/>
    </button>
    <button
        type="button"
        class="komelia-mark-popover-action is-icon"
        aria-label={t('Copy')}
        title={t('Copy')}
        onclick={onCopy}
    >
      <Fa icon={faCopy}/>
    </button>
    <button
        type="button"
        class="komelia-mark-popover-action is-icon is-danger"
        aria-label={t('Delete')}
        title={t('Delete')}
        onclick={onDelete}
    >
      <Fa icon={faTrashCan}/>
    </button>
  </div>
</div>

<script setup lang="ts">
import {computed, nextTick, onBeforeUnmount, ref, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {
  mdiCheck,
  mdiClose,
  mdiContentCopy,
  mdiDelete,
  mdiDownload,
  mdiShareVariant,
} from '@mdi/js'
import type {KomgaReaderAnnotationDto} from '@/external'
import '../../../shared/note-modal.css'
import {
  ANNOTATION_COLORS,
  ANNOTATION_STYLES,
  QUOTE_CARD_THEMES,
  renderQuoteCardDataUrl,
  renderQuoteCardToCanvas,
  type AnnotationStyle,
  type QuoteCardTheme,
} from '../../../shared/annotation-utils.mjs'

type ModalTab = 'note' | 'card'

const TAB_NOTE: ModalTab = 'note'
const TAB_CARD: ModalTab = 'card'
const DEFAULT_ANNOTATION_COLOR = '#facc15'
const DEFAULT_CARD_ASPECT_HEIGHT = 460

const CARD_THEME_KEYS: Record<QuoteCardTheme, string> = {
  light: 'epubreader.study.card_light',
  sepia: 'epubreader.study.card_sepia',
  dark: 'epubreader.study.card_dark',
}

interface AnnotationNoteDialogProps {
  busy?: boolean
  modelValue: boolean
  annotation: KomgaReaderAnnotationDto | null
  isNew: boolean
  bookTitle: string
  cardTheme?: QuoteCardTheme
  initialShowCard?: boolean
}

interface NoteSavePayload {
  noteText: string
  color: string
  style: AnnotationStyle
}

interface ImageExportPayload {
  dataUrl: string
  fileName: string
}

const props = withDefaults(defineProps<AnnotationNoteDialogProps>(), {
  cardTheme: 'light',
  initialShowCard: false,
})

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'save', payload: NoteSavePayload): void
  (e: 'delete', annotation: KomgaReaderAnnotationDto): void
  (e: 'copyQuote', text: string): void
  (e: 'shareImage', payload: ImageExportPayload): void
  (e: 'saveImage', payload: ImageExportPayload): void
}>()

const {t} = useI18n()

const activeTab = ref<ModalTab>(TAB_NOTE)
const draftNoteText = ref('')
const draftColor = ref(DEFAULT_ANNOTATION_COLOR)
const draftStyle = ref<AnnotationStyle>('highlight')
const selectedCardTheme = ref<QuoteCardTheme>('light')
const cardAspectHeight = ref(DEFAULT_CARD_ASPECT_HEIGHT)

const dialogRef = ref<HTMLElement | null>(null)
const textareaRef = ref<HTMLTextAreaElement | null>(null)
const previewCanvasRef = ref<HTMLCanvasElement | null>(null)
let previouslyFocusedElement: HTMLElement | null = null

const isVisible = computed(() => props.modelValue && props.annotation !== null)
const dialogTitle = computed(() => t('epubreader.study.edit_note_title'))
const safeFileName = computed(() => {
  const cleaned = (props.bookTitle || 'quote').trim().replace(/[\\/:*?"<>|]+/g, '_').slice(0, 28)
  return `${cleaned || 'quote'}-card.png`
})

function closeDialog(): void {
  if (props.busy) return
  emit('update:modelValue', false)
}

function restoreFocus(): void {
  if (previouslyFocusedElement) {
    previouslyFocusedElement.focus({preventScroll: true})
    previouslyFocusedElement = null
  }
}

watch(activeTab, tab => {
  if (tab === TAB_CARD && textareaRef.value && document.activeElement === textareaRef.value) {
    textareaRef.value.blur()
  }
})

watch(
  [() => props.modelValue, () => props.annotation, () => props.initialShowCard, () => props.cardTheme],
  ([open, annotation, initialShowCard, cardTheme]) => {
    if (open && annotation) {
      previouslyFocusedElement = document.activeElement instanceof HTMLElement ? document.activeElement : null
      draftNoteText.value = annotation.noteText || ''
      draftColor.value = annotation.color || DEFAULT_ANNOTATION_COLOR
      draftStyle.value = annotation.style || 'highlight'
      activeTab.value = initialShowCard ? TAB_CARD : TAB_NOTE
      selectedCardTheme.value = cardTheme
      void nextTick(() => {
        if (activeTab.value === TAB_NOTE && textareaRef.value) {
          textareaRef.value.focus({preventScroll: true})
        } else {
          const firstBtn = dialogRef.value?.querySelector<HTMLElement>('button:not([disabled])')
          firstBtn?.focus({preventScroll: true})
        }
      })
    } else if (!open) {
      restoreFocus()
    }
  },
  {immediate: true},
)

watch(
  [
    isVisible,
    activeTab,
    () => props.annotation,
    draftNoteText,
    draftColor,
    selectedCardTheme,
    () => props.bookTitle,
    previewCanvasRef,
  ],
  ([visible, tab, annotation, note, color, cardTheme, title, canvas], _prev, onCleanup) => {
    if (!visible || tab !== TAB_CARD || !annotation || !canvas) return
    const rafId = requestAnimationFrame(() => {
      const dims = renderQuoteCardToCanvas(canvas, {
        quote: annotation.quoteText,
        note,
        bookTitle: title,
        chapterTitle: annotation.chapterTitle || '',
        theme: cardTheme,
        accentColor: color,
      })
      if (dims?.height) {
        cardAspectHeight.value = dims.height
      }
    })
    onCleanup(() => cancelAnimationFrame(rafId))
  },
)

onBeforeUnmount(() => {
  restoreFocus()
})

function buildExportDataUrl(): string {
  const annotation = props.annotation
  if (!annotation) return ''
  if (activeTab.value === TAB_CARD && previewCanvasRef.value) {
    const dims = renderQuoteCardToCanvas(previewCanvasRef.value, {
      quote: annotation.quoteText,
      note: draftNoteText.value,
      bookTitle: props.bookTitle,
      chapterTitle: annotation.chapterTitle || '',
      theme: selectedCardTheme.value,
      accentColor: draftColor.value,
    })
    if (dims) {
      return previewCanvasRef.value.toDataURL('image/png')
    }
  }
  return renderQuoteCardDataUrl({
    quote: annotation.quoteText,
    note: draftNoteText.value,
    bookTitle: props.bookTitle,
    chapterTitle: annotation.chapterTitle || '',
    theme: selectedCardTheme.value,
    accentColor: draftColor.value,
  })
}

function handleShareClick(): void {
  const dataUrl = buildExportDataUrl()
  if (dataUrl) {
    emit('shareImage', {dataUrl, fileName: safeFileName.value})
  }
}

function handleSaveImageClick(): void {
  const dataUrl = buildExportDataUrl()
  if (dataUrl) {
    emit('saveImage', {dataUrl, fileName: safeFileName.value})
  }
}

function handleSaveNote(): void {
  emit('save', {
    noteText: draftNoteText.value.trim(),
    color: draftColor.value,
    style: draftStyle.value,
  })
}

function handleDelete(): void {
  if (props.annotation) {
    emit('delete', props.annotation)
  }
}

function handleDialogKeydown(event: KeyboardEvent): void {
  event.stopPropagation()
  if (event.key === 'Escape') {
    event.preventDefault()
    closeDialog()
    return
  }
  if (event.key !== 'Tab' || !dialogRef.value) return
  const focusables = Array.from(
    dialogRef.value.querySelectorAll<HTMLElement>(
      'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])',
    ),
  ).filter(el => el.offsetParent !== null)
  if (focusables.length === 0) return
  const first = focusables[0]
  const last = focusables[focusables.length - 1]
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault()
    first.focus()
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="isVisible && annotation"
      class="komelia-note-overlay"
      data-komelia-study-ui
      role="presentation"
      @pointerdown.stop
      @touchstart.stop
      @touchmove.stop
      @touchend.stop
      @click.self.stop="closeDialog"
    >
      <section
        ref="dialogRef"
          :inert="busy"
          :aria-busy="busy"
        class="komelia-note-card"
        :class="[`is-${props.cardTheme}`]"
        role="dialog"
        aria-modal="true"
        :aria-label="dialogTitle"
        @keydown="handleDialogKeydown"
        @click.stop
      >
        <header class="komelia-note-header">
          <div class="komelia-note-tabs" role="tablist" :aria-label="dialogTitle">
            <button
              type="button"
              role="tab"
              class="komelia-note-tab"
              :class="{'is-active': activeTab === TAB_NOTE}"
              :aria-selected="activeTab === TAB_NOTE"
              @click="activeTab = TAB_NOTE"
            >
              {{ t('epubreader.study.write_note') }}
            </button>
            <button
              type="button"
              role="tab"
              class="komelia-note-tab"
              :class="{'is-active': activeTab === TAB_CARD}"
              :aria-selected="activeTab === TAB_CARD"
              @click="activeTab = TAB_CARD"
            >
              {{ t('epubreader.study.quote_card') }}
            </button>
          </div>

          <button
            type="button"
            class="komelia-note-close"
            :aria-label="t('common.close')"
            @click="closeDialog"
          >
            <svg viewBox="0 0 24 24" class="komelia-note-icon-svg" aria-hidden="true">
              <path :d="mdiClose" fill="currentColor"/>
            </svg>
          </button>
        </header>

        <div class="komelia-note-body">
          <template v-if="activeTab === TAB_NOTE">
            <div class="komelia-note-quote-box">
              <span class="komelia-note-quote-bar" :style="{backgroundColor: draftColor}"/>
              <p class="komelia-note-quote-text">{{ annotation.quoteText }}</p>
              <button
                type="button"
                class="komelia-note-quote-copy"
                :aria-label="t('epubreader.study.copy_quote')"
                :title="t('epubreader.study.copy_quote')"
                @click="emit('copyQuote', annotation.quoteText)"
              >
                <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                  <path :d="mdiContentCopy" fill="currentColor"/>
                </svg>
              </button>
            </div>

            <div class="komelia-note-style-controls">
              <div class="komelia-note-swatch-row">
                <button
                  v-for="swatch in ANNOTATION_COLORS"
                  :key="swatch.value"
                  type="button"
                  class="komelia-note-swatch"
                  :class="{'is-selected': draftColor.toLowerCase() === swatch.value.toLowerCase()}"
                  :style="{backgroundColor: swatch.value}"
                  :aria-label="swatch.label"
                  :aria-pressed="draftColor.toLowerCase() === swatch.value.toLowerCase()"
                  @click="draftColor = swatch.value"
                >
                  <svg
                    v-if="draftColor.toLowerCase() === swatch.value.toLowerCase()"
                    viewBox="0 0 24 24"
                    class="komelia-note-swatch-check"
                    aria-hidden="true"
                  >
                    <path :d="mdiCheck" fill="currentColor"/>
                  </svg>
                </button>
              </div>

              <div class="komelia-note-segment-track">
                <button
                  v-for="styleOpt in ANNOTATION_STYLES"
                  :key="styleOpt"
                  type="button"
                  class="komelia-note-segment-btn"
                  :class="{'is-selected': draftStyle === styleOpt}"
                  :aria-pressed="draftStyle === styleOpt"
                  @click="draftStyle = styleOpt"
                >
                  {{ t(`epubreader.study.style_${styleOpt}`) }}
                </button>
              </div>
            </div>

            <div class="komelia-note-field-group">
              <label class="komelia-note-field-label" for="komelia-komga-note-input">
                {{ t('epubreader.study.note_label') }}
              </label>
              <textarea
                id="komelia-komga-note-input"
                ref="textareaRef"
                v-model="draftNoteText"
                rows="4"
                :placeholder="t('epubreader.study.note_placeholder')"
                class="komelia-note-textarea"
              />
            </div>
          </template>

          <template v-else>
            <div class="komelia-note-card-preview-frame">
              <canvas
                ref="previewCanvasRef"
                class="komelia-note-card-canvas"
                :style="{aspectRatio: `720 / ${cardAspectHeight}`}"
                :aria-label="t('epubreader.study.quote_card')"
              />
            </div>

            <div class="komelia-note-card-toolbar">
              <div class="komelia-note-segment-track" role="group" :aria-label="t('epubreader.study.card_style')">
                <button
                  v-for="themeOpt in QUOTE_CARD_THEMES"
                  :key="themeOpt"
                  type="button"
                  class="komelia-note-segment-btn"
                  :class="{'is-selected': selectedCardTheme === themeOpt}"
                  :aria-pressed="selectedCardTheme === themeOpt"
                  @click="selectedCardTheme = themeOpt"
                >
                  {{ t(CARD_THEME_KEYS[themeOpt]) }}
                </button>
              </div>

              <div class="komelia-note-card-share-actions">
                <button type="button" class="komelia-note-btn-secondary" @click="handleSaveImageClick">
                  <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                    <path :d="mdiDownload" fill="currentColor"/>
                  </svg>
                  <span>{{ t('epubreader.study.save_image') }}</span>
                </button>
                <button type="button" class="komelia-note-btn-primary" @click="handleShareClick">
                  <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                    <path :d="mdiShareVariant" fill="currentColor"/>
                  </svg>
                  <span>{{ t('epubreader.study.share_image') }}</span>
                </button>
              </div>
            </div>
          </template>
        </div>

        <footer class="komelia-note-footer">
          <div class="komelia-note-footer-left">
            <button
              v-if="!isNew"
              type="button"
              class="komelia-note-icon-btn is-danger"
              :aria-label="t('epubreader.study.delete')"
              :title="t('epubreader.study.delete')"
              @click="handleDelete"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiDelete" fill="currentColor"/>
              </svg>
            </button>
            <button
              v-if="activeTab === TAB_NOTE"
              type="button"
              class="komelia-note-icon-btn"
              :aria-label="t('epubreader.study.share_image')"
              :title="t('epubreader.study.share_image')"
              @click="handleShareClick"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiShareVariant" fill="currentColor"/>
              </svg>
            </button>
          </div>

          <div class="komelia-note-footer-right">
            <button type="button" class="komelia-note-btn-ghost" @click="closeDialog">
              {{ t('epubreader.study.cancel') }}
            </button>
            <button type="button" class="komelia-note-btn-primary" @click="handleSaveNote">
              {{ t('epubreader.study.save') }}
            </button>
          </div>
        </footer>
      </section>
    </div>
  </Teleport>
</template>

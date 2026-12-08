<template>
  <div id="root" :key="bookId" :class="appearanceClass('reader-paper')">
    <v-slide-y-transition>
      <epub-reader-toolbar
          v-if="showToolbars"
          :title="series?.metadata?.title || book?.metadata?.title || ''"
          :paper-title="book?.metadata?.title"
          :subtitle="series?.metadata?.title ? book?.metadata?.title : undefined"
          :has-navigation="hasToc || hasLandmarks || hasPageList"
          :is-toc-open="showToc"
          :is-settings-open="showSettings"
          :is-fullscreen-available="fullscreenIsAvailable"
          :book-navigation="{
            previousDisabled: readerLoading || siblings?.previous.status === SiblingStatus.Loading,
            nextDisabled: readerLoading || siblings?.next.status === SiblingStatus.Loading,
          }"
          @close="closeBook"
          @toggle-toc="showToc = !showToc"
          @toggle-settings="toggleSettings"
          @toggle-help="showHelp = !showHelp"
          @fullscreen="switchFullscreen"
          @previous-book="previousBook"
          @next-book="nextBook"
          @overflow-visibility-change="isOverflowMenuOpen = $event"
      />
    </v-slide-y-transition>

    <v-slide-y-reverse-transition>
      <!-- Bottom Toolbar-->
      <v-toolbar
          data-komelia-chrome
          data-komelia-toolbar="bottom"
          data-komelia-reader-progress
          dense
          elevation="1"
          class="settings full-width"
          style="position: fixed; bottom: 0;z-index: 14"
          horizontal
          v-if="showToolbars"
      >
        <v-btn data-komelia-reader-progress-detail icon :disabled="readerLoading || siblings?.previous.status === SiblingStatus.Loading"
               :aria-label="t('epubreader.previous_book')" @click="previousBook">
          <v-icon :icon="mdiUndo"/>
        </v-btn>

        <v-spacer/>

        <v-btn
            icon
            :disabled="!historyCanGoBack"
            :aria-label="t('epubreader.shortcuts.previous')"
            @click="historyBack"
        >
          <v-icon :icon="mdiChevronLeft"/>
        </v-btn>

        <span v-if="verticalScroll" data-komelia-reader-progress-detail class="mx-2" style="font-size: 0.85em">
          {{ progressionTotalPercentage }}
        </span>
        <span data-komelia-reader-progress-summary>
          {{ progressionTitle || t('epubreader.current_chapter') }} · {{ progressionTotalPercentage }}
        </span>

        <v-btn
            icon
            :disabled="!historyCanGoForward"
            :aria-label="t('epubreader.shortcuts.next')"
            @click="historyForward"
        >
          <v-icon :icon="mdiChevronRight"/>
        </v-btn>

        <v-spacer/>

        <v-btn data-komelia-reader-progress-detail icon :disabled="readerLoading || siblings?.next.status === SiblingStatus.Loading"
               :aria-label="t('epubreader.next_book')" @click="nextBook">
          <v-icon :icon="mdiRedo"/>
        </v-btn>
      </v-toolbar>
    </v-slide-y-reverse-transition>

    <v-navigation-drawer
        data-komelia-chrome data-komelia-popup data-komelia-reader-contents
        v-model="showToc"
        temporary
        :width="smAndUp ? 500 : width - 50"
    >
      <v-tabs color="primary" grow v-model="tab">
        <v-tab value="hasToc" v-if="hasToc">
          <v-icon :icon="mdiTableOfContents"/>
        </v-tab>
        <v-tab value="hasLandmarks" v-if="hasLandmarks">
          <v-icon :icon="mdiEiffelTower"/>
        </v-tab>
        <v-tab value="hasPageList" v-if="hasPageList">
          <v-icon :icon="mdiNumeric"/>
        </v-tab>
      </v-tabs>

      <v-tabs-window v-model="tab">
        <v-tabs-window-item value="hasToc" v-if="hasToc">
          <toc-list :toc="tableOfContents" @goto="goToEntry"/>
        </v-tabs-window-item>
        <v-tabs-window-item value="hasLandmarks" v-if="hasLandmarks">
          <toc-list :toc="landmarks" @goto="goToEntry"/>
        </v-tabs-window-item>
        <v-tabs-window-item value="hasPageList" v-if="hasPageList">
          <toc-list :toc="pageList" @goto="goToEntry"/>
        </v-tabs-window-item>
      </v-tabs-window>
    </v-navigation-drawer>

    <v-dialog :model-value="!!footnoteTrigger" max-width="480" aria-labelledby="reader-footnote-title"
              @update:model-value="open => { if (!open) closeFootnote() }">
      <v-card :class="appearanceClass('reader-paper')" class="footnote-card">
        <v-card-title id="reader-footnote-title">{{ t('epubreader.footnote') }}</v-card-title>
        <v-card-text class="footnote-text" aria-live="polite">{{ footnoteBody }}</v-card-text>
        <v-card-actions><v-spacer/><v-btn @click="closeFootnote">{{ t('common.close') }}</v-btn></v-card-actions>
      </v-card>
    </v-dialog>

    <header id="headerMenu"/>

    <v-fade-transition>
      <div
          v-if="readerLoading"
          class="reader-loading-overlay"
          :class="appearanceClass('bg')"
          role="status"
          aria-live="polite"
      >
        <v-progress-circular indeterminate color="primary" size="40" width="3"/>
        <span>{{ t('epubreader.loading_book') }}</span>
      </div>
    </v-fade-transition>

    <div id="D2Reader-Container" style="height: 100vh" :class="appearanceClass('bg')">
      <main
          tabindex=-1
          id="iframe-wrapper"
          style="height: 100vh"
          :style="readerContainerMotionStyle"
          @click="clickThrough"
          @touchstart="touchStart"
          @touchmove.passive="touchMove"
          @touchcancel="touchCancel"
          @touchend="touchEnd"
      >
        <div id="reader-loading"></div>
        <div id="reader-error"></div>
      </main>
    </div>

    <footer id="footerMenu"/>

    <div
        v-if="immersionState.statusBarEnabled && !showToolbars && !readerLoading && !showToc && !showSettings"
        class="komelia-micro-status"
        :class="[appearanceClass(), appearanceClass('reader-paper')]"
        aria-hidden="true"
    >
      <div class="komelia-micro-top" v-if="microStatusTitle">
        <span class="komelia-micro-pill text-truncate">{{ microStatusTitle }}</span>
      </div>
      <div class="komelia-micro-bottom">
        <span class="komelia-micro-pill text-truncate">
          <template v-if="!verticalScroll">
            {{ t('epubreader.page_of', {page: progressionPage, count: progressionPageCount}) }} · {{ progressionTotalPercentage }}
          </template>
          <template v-else>
            {{ progressionTotalPercentage }}
          </template>
        </span>
        <span class="komelia-micro-pill" v-if="microDeviceMeta">{{ microDeviceMeta }}</span>
      </div>
    </div>

    <div
        v-if="jumpReturnTarget && !showToc"
        class="komelia-jump-return-wrap"
        :style="{bottom: showToolbars ? '74px' : '38px'}"
    >
      <div class="komelia-jump-return-pill">
        <button type="button" class="komelia-jump-return-btn" @click="returnToJumpOrigin">
          <v-icon :icon="mdiUndo" size="16"/>
          <span>{{ t('epubreader.return_to_previous_position') }}</span>
        </button>
        <button
            type="button"
            class="komelia-jump-dismiss-btn"
            :aria-label="t('epubreader.dismiss_return_pill')"
            @click="dismissJumpReturn"
        >
          <v-icon :icon="mdiClose" size="14"/>
        </button>
      </div>
    </div>

    <reader-settings-sheet
        v-model="showSettings"
        v-model:font-size="fontSize"
        v-model:line-height="lineHeight"
        v-model:appearance="appearance"
        v-model:vertical-scroll="verticalScroll"
        v-model:column-count="columnCount"
        v-model:reading-direction="readingDirection"
        v-model:navigation-click="navigationClick"
        v-model:page-margins="pageMargins"
        :theme="chromeTheme"
        :fixed-layout="fixedLayout"
        :appearances="appearances"
        :reading-dirs="readingDirs"
        :column-counts="columnCounts"
        :immersion-state="immersionState"
        @update-immersion="applyImmersionPatch"
    />

    <v-snackbar
        v-model="notification.enabled"
        centered
        :timeout="notification.timeout"
    >
      <p class="text-h6 text-center ma-0">
        {{ notification.message }}
      </p>
    </v-snackbar>

    <shortcut-help-dialog
        v-model="showHelp"
        :shortcuts="shortcutsHelp"
    />
  </div>
</template>

<script setup lang="ts">
import {useI18n} from 'vue-i18n'
import {computed, ComputedRef, nextTick, onBeforeUnmount, onMounted, reactive, Ref, ref, watch} from 'vue'
import { refreshChromeAppearance } from '../../../shared/chrome-appearance.mjs'
import D2Reader, {Locator, ReadingPosition} from '@d-i-t-a/reader'
import {Locations} from "@d-i-t-a/reader/dist/types/model/Locator";
import {BookDto} from '@/types/komga-books'
import {getBookTitleCompact} from '@/functions/book-title'
import {SeriesDto} from '@/types/komga-series'
import {TocEntry} from '@/types/epub'
import TocList from '@/components/TocList.vue'
import EpubReaderToolbar from '@/components/EpubReaderToolbar.vue'
import {flattenToc} from '@/functions/toc'
import ShortcutHelpDialog from '@/components/ShortcutHelpDialog.vue'
import ReaderSettingsSheet from '@/components/ReaderSettingsSheet.vue'
import {navigateChapterAtScrollBoundary, setupChapterScrollNavigation} from '@/functions/chapterScrollNavigation'
import {BookSiblingState, BookSiblings, SiblingStatus} from '@/functions/bookSiblingState'
import {createR2Progression, r2ProgressionToReadingPosition} from '@/functions/readium'
import {useDisplay, useRtl} from "vuetify";
import {EpubReaderSettings} from "@/types/epub-reader-settings";
import {externalFunctions} from "@/main";
import type {EpubDeviceStatus, EpubImmersionPatch, EpubImmersionState} from '@/external'
import {KomgaJumpHistory} from '@/functions/jumpHistory'
import {watchNativeExit} from '../../../shared/native-exit'
import {listenForFootnotes} from '@/functions/footnote'
import {loadPublicationContent} from '@/functions/publicationContent'
import {
  mdiChevronLeft,
  mdiChevronRight,
  mdiClose,
  mdiEiffelTower,
  mdiNumeric,
  mdiRedo,
  mdiTableOfContents,
  mdiUndo
} from '@mdi/js'

const bookId = ref('')
const {t} = useI18n()
const {width, height, smAndUp} = useDisplay()
const {isRtl} = useRtl()
isRtl.value = false

const immersionState = reactive<EpubImmersionState>({
  keepScreenOn: false,
  screenBrightness: null,
  statusBarEnabled: true,
  volumeKeysNavigation: false,
  pageTurnAnimation: true,
  supportsBrightnessControl: false,
  supportsKeepScreenOn: false,
  isMobile: false,
})

function formatClockHhMm(): string {
  const now = new Date()
  return `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`
}

const deviceStatus = reactive<EpubDeviceStatus>({
  timeText: formatClockHhMm(),
  batteryPercent: null,
  isCharging: false,
})

const jumpHistory = new KomgaJumpHistory()
const jumpReturnTarget = ref<Locator | null>(null)
const dragPreviewX = ref(0)
const isDraggingHorizontal = ref(false)
const pageTransitionX = ref(0)
const pageTransitionOpacity = ref(1)
const pageTransitionActive = ref(false)
let commandLoopStopped = false
let deviceStatusTimer: number | undefined
let pageTransitionClearTimer: number | undefined
let pageTransitionRafId: number | undefined
let touchAxisLock: 'h' | 'v' | null = null

const prefersReducedMotion = (): boolean =>
  typeof window !== 'undefined' &&
  typeof window.matchMedia === 'function' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches

const readerContainerMotionStyle = computed(() => {
  const translate = isDraggingHorizontal.value ? dragPreviewX.value : pageTransitionX.value
  return {
    transform: translate !== 0 ? `translate3d(${translate}px, 0, 0)` : 'translate3d(0, 0, 0)',
    opacity: pageTransitionOpacity.value,
    transition: isDraggingHorizontal.value
      ? 'none'
      : pageTransitionActive.value
        ? 'transform 190ms cubic-bezier(0.22, 1, 0.36, 1), opacity 190ms ease-out'
        : 'transform 150ms ease-out',
  }
})

const microStatusTitle = computed(() =>
  progressionTitle.value || book.value?.metadata?.title || ''
)

const microDeviceMeta = computed(() => {
  const battery = deviceStatus.batteryPercent !== null
    ? `${deviceStatus.isCharging ? '⚡' : ''}${deviceStatus.batteryPercent}%`
    : ''
  return [deviceStatus.timeText, battery].filter(Boolean).join(' · ')
})

async function applyImmersionPatch(patch: EpubImmersionPatch): Promise<void> {
  Object.assign(immersionState, {
    ...(patch.keepScreenOn !== undefined ? {keepScreenOn: patch.keepScreenOn} : {}),
    ...(patch.clearScreenBrightness
      ? {screenBrightness: null}
      : patch.screenBrightness !== undefined
        ? {screenBrightness: patch.screenBrightness}
        : {}),
    ...(patch.statusBarEnabled !== undefined ? {statusBarEnabled: patch.statusBarEnabled} : {}),
    ...(patch.volumeKeysNavigation !== undefined ? {volumeKeysNavigation: patch.volumeKeysNavigation} : {}),
    ...(patch.pageTurnAnimation !== undefined ? {pageTurnAnimation: patch.pageTurnAnimation} : {}),
  })
  const committed = await externalFunctions.updateReaderImmersionState(patch)
  Object.assign(immersionState, committed)
}

async function refreshDeviceStatus(): Promise<void> {
  const next = await externalFunctions.getDeviceStatus()
  Object.assign(deviceStatus, {
    ...next,
    timeText: next.timeText || formatClockHhMm(),
  })
}

function triggerPageTurnAnimation(direction: 'next' | 'previous'): void {
  if (verticalScroll.value || !immersionState.pageTurnAnimation || prefersReducedMotion()) return
  if (pageTransitionRafId !== undefined) cancelAnimationFrame(pageTransitionRafId)
  if (pageTransitionClearTimer !== undefined) window.clearTimeout(pageTransitionClearTimer)
  const signedDirection = effectiveRtl.value
    ? (direction === 'next' ? -1 : 1)
    : (direction === 'next' ? 1 : -1)
  pageTransitionActive.value = false
  pageTransitionX.value = signedDirection * 18
  pageTransitionOpacity.value = 0.9
  pageTransitionRafId = requestAnimationFrame(() => {
    pageTransitionRafId = requestAnimationFrame(() => {
      pageTransitionActive.value = true
      pageTransitionX.value = 0
      pageTransitionOpacity.value = 1
      pageTransitionClearTimer = window.setTimeout(() => {
        pageTransitionActive.value = false
      }, 220)
    })
  })
}

const fullscreenIsAvailable = ref(true)
const d2Reader = ref({} as D2Reader)
const book = ref(undefined as unknown as BookDto)
const series = ref(undefined as unknown as SeriesDto)
const siblings = ref<BookSiblings<BookDto>>()
const siblingState = new BookSiblingState<BookDto>({
  load: (id, direction) => direction === 'next'
    ? externalFunctions.bookGetBookSiblingNext(id)
    : externalFunctions.bookGetBookSiblingPrevious(id),
  changed: state => { siblings.value = state },
  open: sibling => {
    cleanupReaderContentSwipeNavigation()
    d2Reader.value.stop()
    void setupState(sibling.id)
  },
  close: closeBook,
  failed: direction => sendNotification(t(`epubreader.sibling_error_${direction}`)),
})
const incognito = ref(false)
const showSettings = ref(false)
const showToolbars = ref(false)
const showToc = ref(false)
const showHelp = ref(false)
const footnoteTrigger = ref<HTMLAnchorElement>()
const footnoteBody = ref('')
let stopNativeExit: (() => void) | undefined
let removeFootnoteListeners: (() => void)[] = []

function closeFootnote() {
  const trigger = footnoteTrigger.value
  footnoteTrigger.value = undefined
  void nextTick(() => trigger?.focus({preventScroll: true}))
}

function attachFootnoteListeners() {
  removeFootnoteListeners.forEach(remove => remove())
  removeFootnoteListeners = []
  for (const frame of Array.from(document.querySelectorAll<HTMLIFrameElement>('#iframe-wrapper iframe'))) {
    if (!frame.contentWindow) continue
    removeFootnoteListeners.push(listenForFootnotes(frame.contentWindow, {
      bookId: bookId.value,
      getContent: href => externalFunctions.d2ReaderGetContent(href),
      open: link => { footnoteBody.value = t('epubreader.loading_book'); footnoteTrigger.value = link },
      show: text => { footnoteBody.value = text },
      unavailable: () => { footnoteBody.value = t('epubreader.footnote_unavailable') },
    }))
  }
}

const isOverflowMenuOpen = ref(false)
const chromeTheme = ref<'light' | 'dark'>('dark')
watch([showToolbars, showSettings, showToc], async states => {
  if (!states[0]) isOverflowMenuOpen.value = false
  if (states.some(Boolean)) {
    const appearance = await refreshChromeAppearance()
    chromeTheme.value = appearance.theme === 'LIGHT' ? 'light' : 'dark'
  }
})
const readerLoading = ref(true)
let readerLoadGeneration = 0
let failedLoadGeneration: number | null | undefined
let requestedChapterHref: string | undefined
const tab: Ref<string> = ref("hasToc")
const readingDirs = ref(
    [
      {
        title: t('enums.epubreader.reading_direction.auto').toString(),
        value: 'auto',
      },
      {
        title: t('enums.epubreader.reading_direction.ltr').toString(),
        value: 'ltr',
      },
      {
        title: t('enums.epubreader.reading_direction.rtl').toString(),
        value: 'rtl',
      },
    ]
)
const appearances = ref(
    [
      {
        text: t('enums.epubreader.appearances.day').toString(),
        value: 'readium-default-on',
        color: 'white',
        class: 'black--text',
      },
      {
        text: t('enums.epubreader.appearances.sepia').toString(),
        value: 'readium-sepia-on',
        color: '#faf4e8',
        class: 'black--text',
      },
      {
        text: t('enums.epubreader.appearances.night').toString(),
        value: 'readium-night-on',
        color: 'black',
        class: 'white--text',
      },
    ]
)

const columnCounts = ref(
    [
      {text: t('enums.epubreader.column_count.auto').toString(), value: 'auto'},
      {text: t('enums.epubreader.column_count.one').toString(), value: '1'},
      {text: t('enums.epubreader.column_count.two').toString(), value: '2'},
    ]
)

const settings = reactive(
    {
      // R2D2BC
      appearance: 'readium-default-on',
      pageMargins: 1,
      lineHeight: 1,
      fontSize: 100,
      verticalScroll: true,
      columnCount: 'auto',
      fixedLayoutMargin: 0,
      fixedLayoutShadow: false,
      direction: 'auto',
      // Epub Reader
      alwaysFullscreen: false,
      navigationClick: true,
      navigationButtons: false, // Retained for compatibility with stored reader settings.
    } as EpubReaderSettings
)
const tocs = reactive({
  toc: undefined as unknown as TocEntry[],
  landmarks: undefined as unknown as TocEntry[],
  pageList: undefined as unknown as TocEntry[],
})
const currentLocation: Ref<undefined | Locator> = ref(undefined)
const historyCanGoBack = ref(false)

const historyCanGoForward = ref(false)
const notification = reactive({
  enabled: false,
  message: '',
  timeout: 4000,
})
const clickTimer: Ref<number | undefined> = ref(undefined)
const swipeStart = reactive({
  x: 0,
  y: 0,
  time: 0,
})
// const forceUpdate = ref(false)
const progressionTitle: Ref<undefined | string> = ref(undefined)
const progressionPage: Ref<undefined | number> = ref(undefined)
const progressionPageCount: Ref<undefined | number> = ref(undefined)
const effectiveDirection = ref('ltr')
const fixedLayout = ref(false)
const SWIPE_DISTANCE_THRESHOLD = 48
const SWIPE_AXIS_RATIO = 1.35
const SWIPE_DURATION_MS = 650
const CHAPTER_NAVIGATION_SETTLE_MS = 80


const effectiveRtl = computed(() => {
  return effectiveDirection.value === 'rtl'
})

const shortcutsD2Reader = {
  'CTRL+Space': {
    description: 'epubreader.shortcuts.previous',
    display: 'CTRL + SPACE',
  },
  'Space': {
    description: 'epubreader.shortcuts.next',
    display: 'SPACE',
  },
}

const shortcutsD2ReaderLTR = {
  'ArrowLeft': {
    description: 'epubreader.shortcuts.previous',
    display: '←',
  },
  'ArrowRight': {
    description: 'epubreader.shortcuts.next',
    display: '→',
  },
}

const shortcutsD2ReaderRTL = {
  'ArrowRight': {
    description: 'epubreader.shortcuts.previous',
    display: '→',
  },
  'ArrowLeft': {
    description: 'epubreader.shortcuts.next',
    display: '←',
  },
}

const epubShortcutsSettingsScroll = {
  'v': {
    description: 'epubreader.shortcuts.scroll',
    display: 'v',
    action: () => changeLayout(true)
  },
}

const epubShortcutsSettings = {
  'p': {
    description: 'epubreader.shortcuts.cycle_pagination',
    display: 'p',
    action: cyclePagination
  },
  'a': {
    description: 'epubreader.shortcuts.cycle_viewing_theme',
    display: 'a',
    action: cycleViewingTheme
  },
  '+': {
    description: 'epubreader.shortcuts.font_size_increase',
    display: '+',
    action: () => changeFontSize(true)
  },
  '-': {
    description: 'epubreader.shortcuts.font_size_decrease',
    display: '-',
    action: () => changeFontSize(false)
  },
  'f': {
    description: 'bookreader.shortcuts.fullscreen',
    display: 'f',
    action: switchFullscreen
  },
}

const epubShortcutsMenus = {
  'm': {
    description: 'bookreader.shortcuts.show_hide_toolbars',
    display: 'm',
    action: toggleToolbars
  },
  's': {
    description: 'bookreader.shortcuts.show_hide_settings',
    display: 's',
    action: toggleSettings
  },
  't': {
    description: 'epubreader.shortcuts.show_hide_toc',
    display: 't',
    action: toggleTableOfContents
  },
  'h': {
    description: 'bookreader.shortcuts.show_hide_help',
    display: 'h',
    action: toggleHelp
  },
  'Escape': {
    description: 'bookreader.shortcuts.close',
    display: 'Escape',
    action: closeDialog
  },
}


const shortcuts: ComputedRef<any> = computed(() => {
  if (fixedLayout.value) {
    return shortcuts
  }
  return Object.assign({}, shortcuts, epubShortcutsSettingsScroll, epubShortcutsSettings, epubShortcutsMenus)
})

const shortcutsHelp = computed(() => {
  let nav = []
  if (effectiveDirection.value === 'rtl') nav.push(
      Object.entries(shortcutsD2ReaderRTL)
          .map(([, value],) => value)
  )
  else nav.push(
      Object.entries(shortcutsD2ReaderLTR)
          .map(([, value],) => value)
  )
  nav.push(
      Object.entries(shortcutsD2Reader).map(([, value],) => value)
  )

  return {
    [t('bookreader.shortcuts.reader_navigation')]: nav.flat(),
    [t('bookreader.shortcuts.settings')]: Object.entries(epubShortcutsSettings).map(([, value],) => value),
    [t('bookreader.shortcuts.menus')]: Object.entries(epubShortcutsMenus).map(([, value],) => value),
  }
})

const progressionTotalPercentage = computed(() => {
  const p = currentLocation.value?.locations?.totalProgression
  if (p !== undefined && Number.isFinite(p)) return `${Math.round(p * 100)}%`
  return ''
})

const tableOfContents = computed(() => {
  if (tocs.toc) return flattenToc(tocs.toc, 1, 0, currentLocation.value?.href)
  return []
})

const landmarks = computed(() => {
  if (tocs.landmarks) return flattenToc(tocs.landmarks, 1, 0, currentLocation.value?.href)
  return []
})
const pageList = computed(() => {
  if (tocs.pageList) return flattenToc(tocs.pageList, 1, 0, currentLocation.value?.href)
  return []
})
const hasToc = computed(() => {
  return tocs.toc?.length > 0
})
const hasLandmarks = computed(() => {
  return tocs.landmarks?.length > 0
})
const hasPageList = computed(() => {
  return tocs.pageList?.length > 0
})
const appearance = computed({
  get(): string {
    return settings.appearance
  },
  set(color: string): void {
    if (appearances.value.map(x => x.value).includes(color)) {
      settings.appearance = color
      d2Reader.value.applyUserSettings({appearance: color})
      externalFunctions.saveReaderSettings(settings)
    }
  },
})
const verticalScroll = computed({
  get(): boolean {
    return settings.verticalScroll
  },
  set(value: string | boolean): void {
    settings.verticalScroll = value as any
    d2Reader.value.applyUserSettings({verticalScroll: value as any})
    externalFunctions.saveReaderSettings(settings)
  },
})
const columnCount = computed({
  get(): string {
    return settings.columnCount
  },
  set(value: string): void {
    if (columnCounts.value.map(x => x.value).includes(value)) {
      settings.columnCount = value
      d2Reader.value.applyUserSettings({columnCount: value as any})
      externalFunctions.saveReaderSettings(settings)
    }
  },
})
const readingDirection = computed({
  get(): string {
    return settings.direction
  },
  set(value: string): void {
    if (readingDirs.value.map(x => x.value).includes(value)) {
      settings.direction = value
      d2Reader.value.applyUserSettings({direction: value as any})
      externalFunctions.saveReaderSettings(settings)
    }
  },
})
const pageMargins = computed({
  get(): number {
    return settings.pageMargins
  },
  set(value: number): void {
    settings.pageMargins = value
    d2Reader.value.applyUserSettings({pageMargins: value})
    externalFunctions.saveReaderSettings(settings)
  },
})
const lineHeight = computed({
  get(): number {
    return settings.lineHeight
  },
  set(value: number): void {
    settings.lineHeight = value
    d2Reader.value.applyUserSettings({lineHeight: value})
    externalFunctions.saveReaderSettings(settings)
  },
})
const fontSize = computed({
  get(): number {
    return settings.fontSize
  },
  set(value: number): void {
    settings.fontSize = value
    d2Reader.value.applyUserSettings({fontSize: value})
    externalFunctions.saveReaderSettings(settings)
  },
})
const navigationClick = computed({
  get(): boolean {
    return settings.navigationClick
  },
  set(value: boolean): void {
    settings.navigationClick = value
    externalFunctions.saveReaderSettings(settings)
  },
})


onBeforeUnmount(() => {
  window.removeEventListener('pagehide', disposeReaderNavigation)
  disposeReaderNavigation()
  d2Reader.value.stop?.()
})

function disposeReaderNavigation(): void {
  commandLoopStopped = true
  if (deviceStatusTimer !== undefined) {
    window.clearInterval(deviceStatusTimer)
    deviceStatusTimer = undefined
  }
  if (pageTransitionRafId !== undefined) cancelAnimationFrame(pageTransitionRafId)
  if (pageTransitionClearTimer !== undefined) window.clearTimeout(pageTransitionClearTimer)
  stopNativeExit?.()
  removeFootnoteListeners.forEach(remove => remove())
  removeFootnoteListeners = []
  siblingState.dispose()
  readerLoadGeneration++
  cleanupReaderContentSwipeNavigation()
}

onMounted(async () => {
  window.addEventListener('pagehide', disposeReaderNavigation)
  stopNativeExit = watchNativeExit({
    waitForRequest: async () => (await window.waitForReaderExit()).result,
    leave: async () => { if (footnoteTrigger.value) closeFootnote(); else await closeBook() },
    onError: error => console.warn('EPUB Back listener ended', error),
  })
  void externalFunctions.getReaderImmersionState().then(state => Object.assign(immersionState, state)).catch(() => {})
  void refreshDeviceStatus().catch(() => {})
  deviceStatusTimer = window.setInterval(() => {
    if (immersionState.statusBarEnabled) void refreshDeviceStatus().catch(() => {})
  }, 30_000)
  void (async () => {
    while (!commandLoopStopped) {
      try {
        const command = await externalFunctions.waitForReaderCommand()
        if (commandLoopStopped || !command) break
        if (command === 'page_next') void navigateForward()
        else if (command === 'page_prev') void navigateBackward()
      } catch (error) {
        console.warn('EPUB command listener ended', error)
        break
      }
    }
  })()
  try {
    const initialBookId = await externalFunctions.getInitialBookId()
    const externalSettings = await externalFunctions.getReaderSettings()
    fullscreenIsAvailable.value = await externalFunctions.isFullscreenAvailable()
    Object.assign(settings, externalSettings)
    if (readerLoadGeneration === 0) await setupState(initialBookId)
  } catch (error) {
    await reportContentFailure(error, null)
  }
})

function previousBook(): void {
  if (!readerLoading.value) void siblingState.navigate('previous')
}

function nextBook(): void {
  if (!readerLoading.value) void siblingState.navigate('next')
}

async function switchFullscreen() {
  await externalFunctions.toggleFullscreen()
}

function toggleToolbars() {
  showToolbars.value = !showToolbars.value
}

function toggleSettings() {
  showSettings.value = !showSettings.value
}

function toggleTableOfContents() {
  showToc.value = !showToc.value
}

function toggleHelp() {
  showHelp.value = !showHelp.value
}

function keyPressed(e: KeyboardEvent) {
  if (isOverflowMenuOpen.value || footnoteTrigger.value) return
  shortcuts.value[e.key]?.action()
}

function clickThrough(e: MouseEvent) {
  let x = e.x
  let y = e.y
  if ((e.target as Node)?.ownerDocument != document) {
    const iframe = e.view?.frameElement
    if (iframe == null) return
    const iframeWrapper = iframe.parentElement?.parentElement
    if (iframeWrapper == null) return
    const scaleComputed = iframeWrapper.getBoundingClientRect().width / iframeWrapper.offsetWidth
    const rect = iframe.getBoundingClientRect()
    x = rect.left + (e.x * scaleComputed)
    y = rect.top + (e.y * scaleComputed)
  }

  if (e.detail === 1) {
    clickTimer.value = setTimeout(() => {
      singleClick(x, y)
    }, 200)
  }
  if (e.detail === 2) {
    clearTimeout(clickTimer.value)
  }
}

function touchStart(e: TouchEvent) {
  if (e.changedTouches.length !== 1) return
  const touch = e.changedTouches[0]
  swipeStart.x = touch.clientX
  swipeStart.y = touch.clientY
  swipeStart.time = e.timeStamp
  touchAxisLock = null
  isDraggingHorizontal.value = false
  dragPreviewX.value = 0
}

function touchMove(e: TouchEvent) {
  if (verticalScroll.value || !immersionState.pageTurnAnimation || prefersReducedMotion()) return
  if (e.changedTouches.length !== 1) return
  const touch = e.changedTouches[0]
  const dx = touch.clientX - swipeStart.x
  const dy = touch.clientY - swipeStart.y
  if (!touchAxisLock) {
    if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return
    touchAxisLock = Math.abs(dx) > Math.abs(dy) * 1.15 ? 'h' : 'v'
  }
  if (touchAxisLock === 'h') {
    isDraggingHorizontal.value = true
    const damped = dx * 0.28
    dragPreviewX.value = Math.max(-42, Math.min(42, damped))
  }
}

function touchCancel() {
  touchAxisLock = null
  isDraggingHorizontal.value = false
  dragPreviewX.value = 0
}

function touchEnd(e: TouchEvent) {
  touchCancel()
  if (e.changedTouches.length !== 1) return

  const touch = e.changedTouches[0]
  const deltaX = touch.clientX - swipeStart.x
  const deltaY = touch.clientY - swipeStart.y
  const absoluteX = Math.abs(deltaX)
  const absoluteY = Math.abs(deltaY)

  if (verticalScroll.value) {
    if (absoluteY < SWIPE_DISTANCE_THRESHOLD || absoluteY < absoluteX * SWIPE_AXIS_RATIO) return
    if (navigateAtVerticalScrollBoundary(deltaY, getReaderScrollElement())) e.preventDefault()
    return
  }

  if (e.timeStamp - swipeStart.time > SWIPE_DURATION_MS) return
  if (absoluteX < SWIPE_DISTANCE_THRESHOLD || absoluteX < absoluteY * SWIPE_AXIS_RATIO) return
  const isNext = effectiveRtl.value ? deltaX > 0 : deltaX < 0
  isNext ? navigateForward() : navigateBackward()
  e.preventDefault()
}

let readerContentSwipeCleanup: (() => void) | undefined
let readerContentSwipeSetupTimer: number | undefined

function scheduleReaderContentSwipeNavigationSetup(): void {
  cleanupReaderContentSwipeNavigation()
  readerContentSwipeSetupTimer = window.setTimeout(setupReaderContentSwipeNavigation, CHAPTER_NAVIGATION_SETTLE_MS)
}

function setupReaderContentSwipeNavigation(): void {
  readerContentSwipeSetupTimer = undefined
  const readerDocument = getReaderContentDocument()
  if (!readerDocument || !getReaderScrollElement()) return

  readerContentSwipeCleanup = setupChapterScrollNavigation({
    document: readerDocument,
    scrollTarget: getReaderScrollElement(),
    isEnabled: () => verticalScroll.value,
    navigateAtBoundary: (deltaY) => navigateAtVerticalScrollBoundary(deltaY, getReaderScrollElement()),
  })
}

function cleanupReaderContentSwipeNavigation(): void {
  if (readerContentSwipeSetupTimer !== undefined) {
    window.clearTimeout(readerContentSwipeSetupTimer)
    readerContentSwipeSetupTimer = undefined
  }
  readerContentSwipeCleanup?.()
  readerContentSwipeCleanup = undefined
}

function getReaderContentDocument(): Document | undefined {
  const iframe = document.querySelector<HTMLIFrameElement>('#iframe-wrapper iframe')
  return iframe?.contentDocument ?? iframe?.contentWindow?.document
}

function getReaderScrollElement(): Element | undefined {
  return document.querySelector('main#iframe-wrapper') ?? undefined
}

function navigateAtVerticalScrollBoundary(deltaY: number, scrollElement?: Element): boolean {
  return navigateChapterAtScrollBoundary(deltaY, d2Reader.value, scrollElement)
}

function singleClick(x: number, y: number) {
  if (verticalScroll.value) {
    if (settings.navigationClick) {
      if (y < height.value / 4) return navigateBackward()
      if (y > height.value * .75) return navigateForward()
    }
  } else {
    if (settings.navigationClick) {
      if (x < width.value / 4) return effectiveRtl.value ? navigateForward() : navigateBackward()
      if (x > width.value * .75) return effectiveRtl.value ? navigateBackward() : navigateForward()
    }
  }
  toggleToolbars()
}

async function navigateForward(): Promise<void> {
  if (verticalScroll.value && d2Reader.value.atEnd) {
    d2Reader.value.nextResource()
    return
  }

  const resourceBeforeNavigation = d2Reader.value.currentResource
  await d2Reader.value.nextPage()
  triggerPageTurnAnimation('next')
  navigateResourceAfterUnchangedBoundary(resourceBeforeNavigation, 'next')
}

async function navigateBackward(): Promise<void> {
  if (verticalScroll.value && d2Reader.value.atStart) {
    d2Reader.value.previousResource()
    return
  }

  const resourceBeforeNavigation = d2Reader.value.currentResource
  await d2Reader.value.previousPage()
  triggerPageTurnAnimation('previous')
  navigateResourceAfterUnchangedBoundary(resourceBeforeNavigation, 'previous')
}

function navigateResourceAfterUnchangedBoundary(
    resourceBeforeNavigation: unknown,
    direction: 'next' | 'previous'
): void {
  if (!verticalScroll.value) return

  window.setTimeout(() => {
    const isStillOnSameResource = d2Reader.value.currentResource === resourceBeforeNavigation
    if (!isStillOnSameResource) return

    if (direction === 'next' && d2Reader.value.atEnd) {
      d2Reader.value.nextResource()
      return
    }

    if (direction === 'previous' && d2Reader.value.atStart) {
      d2Reader.value.previousResource()
    }
  }, CHAPTER_NAVIGATION_SETTLE_MS)
}

async function reportContentFailure(
    error: unknown,
    generation: number | null,
    chapterHref = requestedChapterHref,
): Promise<void> {
  if ((generation ?? 0) !== readerLoadGeneration || failedLoadGeneration === generation) return
  failedLoadGeneration = generation
  console.error('Unable to open EPUB content', error)
  try {
    await externalFunctions.readerContentFailed({generation, chapterHref})
  } catch (bridgeError) {
    console.warn('EPUB failure could not be delivered to the host', bridgeError)
  }
}

async function setupState(currentBookId: string): Promise<void> {
  jumpHistory.reset()
  jumpReturnTarget.value = null
  const loadGeneration = ++readerLoadGeneration
  readerLoading.value = true
  requestedChapterHref = undefined
  try {
    await externalFunctions.readerContentLoading({generation: loadGeneration, bookId: currentBookId})
    if (loadGeneration === readerLoadGeneration) await loadPublication(currentBookId, loadGeneration)
  } catch (error) {
    await reportContentFailure(error, loadGeneration)
  }
}

async function loadPublication(currentBookId: string, loadGeneration: number) {
  siblingState.reset(currentBookId)
  bookId.value = currentBookId
  book.value = await externalFunctions.bookGet(currentBookId)
  series.value = await externalFunctions.getOneSeries(book.value.seriesId)

  const progression = await externalFunctions.bookGetProgression(currentBookId)
  const serverUrl = await externalFunctions.getServerUrl()
  const positionsUrl = new URL(`${serverUrl}/api/v1/books/${currentBookId}/positions`)
  const canUsePositions = await hasUsablePositionsService({
    isLocal: book.value.libraryId.startsWith('local-library-'), url: positionsUrl,
  })
  let initialLocation: ReadingPosition | undefined = undefined
  if (progression != undefined) {
    initialLocation = r2ProgressionToReadingPosition(currentBookId, progression)
  }

// parse query params to get context and contextId
// if (this.$route.query.contextId && this.$route.query.context
//   && Object.values(ContextOrigin).includes(this.$route.query.context as ContextOrigin)) {
//   this.context = {
//     origin: this.$route.query.context as ContextOrigin,
//     id: this.$route.query.contextId as string,
//   }
//   this.book.context = this.context
//   //   if (this?.context.origin === ContextOrigin.READLIST) {
//   //     this.contextName = (await (this.$komgaReadLists.getOneReadList(this.context.id))).name
//   //     document.title = `Komga - ${this.contextName} - ${this.book.metadata.title}`
//   //   }
// } else {
  document.title = `Komga - ${getBookTitleCompact(book.value.metadata.title, series.value.metadata.title)}`
// }

  incognito.value = await externalFunctions.isIncognito()
  d2Reader.value = await D2Reader.load({
    url: new URL(`${serverUrl}/api/v1/books/${currentBookId}/manifest`),

    userSettings: settings,
    storageType: 'memory',
    lastReadingPosition: initialLocation,
    injectables: [
      {
        type: 'style',
        url: new URL('../styles/readium/ReadiumCSS-before.css', import.meta.url).toString(),
        r2before: true,
      },
      {
        type: 'style',
        url: new URL('../styles/readium/ReadiumCSS-default.css', import.meta.url).toString(),
        r2default: true,
      },
      {
        type: 'style',
        url: new URL('../styles/readium/ReadiumCSS-after.css', import.meta.url).toString(),
        r2after: true,
      },
      {type: 'style', url: new URL('../styles/r2d2bc/popup.css', import.meta.url).toString()},
      {type: 'style', url: new URL('../styles/r2d2bc/popover.css', import.meta.url).toString()},
      {type: 'style', url: new URL('../styles/r2d2bc/style.css', import.meta.url).toString()},
    ],
    requestConfig: {
      credentials: 'include',
    },
    attributes: {
      margin: 0, // subtract this from the iframe height, when setting the iframe minimum height
      navHeight: 10, // used for positioning the toolbox
      iframePaddingTop: 20, // top padding inside iframe
      bottomInfoHeight: 35, // #reader-info-bottom height
    },
    rights: {
      enableBookmarks: false,
      enableAnnotations: false,
      enableTTS: false,
      enableSearch: false,
      enableTimeline: false,
      enableDefinitions: false,
      enableContentProtection: false,
      enableMediaOverlays: false,
      enablePageBreaks: false,
      // Local positions are cached by background library inspection; never scan the book before first paint.
      autoGeneratePositions: false,
      enableLineFocus: false,
      customKeyboardEvents: false,
      enableHistory: true,
      enableCitations: false,
      enableConsumption: false,
    },
    services: canUsePositions ? {positions: positionsUrl} : {},
    api: {
      getContent: (href: string) => loadPublicationContent({
        href,
        bookId: currentBookId,
        load: externalFunctions.d2ReaderGetContent,
        onFailure: error => {
          const requested = requestedChapterHref
          const chapterHref = requested && requested.split('#', 1)[0] === href.split('#', 1)[0] ? requested : href
          void reportContentFailure(error, loadGeneration, chapterHref)
        },
      }),
      getContentBytesLength: externalFunctions.d2ReaderGetContentBytesLength,
      updateCurrentLocation: updateCurrentLocation,
      keydownFallthrough: keyPressed,
      clickThrough: clickThrough,
      resourceReady: () => handleResourceReady(loadGeneration),
      onError: error => { void reportContentFailure(error, loadGeneration) },
      positionInfo: updatePositionInfo,
      chapterInfo: updateChapterInfo,
      direction: updateDirection,
    },
  })

  fixedLayout.value = d2Reader.value.publicationLayout === 'fixed'

  if (loadGeneration !== readerLoadGeneration) return

  tocs.toc = d2Reader.value.tableOfContents
  tocs.landmarks = d2Reader.value.landmarks
  tocs.pageList = d2Reader.value.pageList

}

function handleResourceReady(loadGeneration: number): void {
  if (loadGeneration !== readerLoadGeneration || failedLoadGeneration === loadGeneration) return
  attachFootnoteListeners()
  scheduleReaderContentSwipeNavigationSetup()
  void hideReaderLoadingAfterFirstPaint(loadGeneration).catch(error => reportContentFailure(error, loadGeneration))
}

async function hasUsablePositionsService(source: {isLocal: boolean; url: URL}): Promise<boolean> {
  if (!source.isLocal) return true
  // An old book may be opened before its background rescan completes. An empty positions
  // array breaks the reader's locator path; retain positionless reading until it is indexed.
  try {
    const response = await fetch(source.url.href)
    if (!response.ok) return false
    const result: unknown = await response.json()
    return typeof result === 'object' && result !== null && 'positions' in result &&
      Array.isArray(result.positions) && result.positions.length > 0
  } catch {
    return false
  }
}

async function hideReaderLoadingAfterFirstPaint(loadGeneration: number): Promise<void> {
  await nextTick()
  const deadline = performance.now() + 15_000

  while (loadGeneration === readerLoadGeneration && performance.now() < deadline) {
    const readerFrame = await readyReaderFrame()
    if (readerFrame) {
      // Image.complete can become true before Android WebView has decoded and
      // composited the resource. Wait for both the publication frame and the
      // host frame so the loading overlay never reveals an intermediate white
      // canvas.
      await nextAnimationFrame(readerFrame)
      await nextAnimationFrame(readerFrame)
      await nextAnimationFrame()
      await nextAnimationFrame()
      await finishContentLoad(loadGeneration)
      return
    }
    await new Promise(resolve => window.setTimeout(resolve, 80))
  }

  await finishContentLoad(loadGeneration)
}

async function finishContentLoad(generation: number): Promise<void> {
  if (generation !== readerLoadGeneration || failedLoadGeneration === generation) return
  await externalFunctions.readerContentReady({generation})
  if (generation === readerLoadGeneration && failedLoadGeneration !== generation) {
    readerLoading.value = false
    requestedChapterHref = undefined
  }
}

async function readyReaderFrame(): Promise<Window | null> {
  const iframes = Array.from(document.querySelectorAll<HTMLIFrameElement>('#iframe-wrapper iframe'))
  for (const iframe of iframes) {
    try {
      const document = iframe.contentDocument
      if (!document || document.readyState !== 'complete') continue
      const images = Array.from(document.images)
      if (images.some(image => !image.complete)) continue

      const renderedImages = images.filter(image => image.naturalWidth > 0 && image.naturalHeight > 0)
      if (renderedImages.length > 0) {
        await Promise.all(renderedImages.map(image => image.decode().catch(() => undefined)))
      }

      const hasImage = renderedImages.some(image => image.complete && image.naturalWidth > 0)
      const hasText = (document.body?.innerText.trim().length ?? 0) > 0
      const hasRenderedMedia = document.querySelector('svg, canvas, video') !== null
      if (hasImage || hasText || hasRenderedMedia) return document.defaultView
    } catch {
      continue
    }
  }
  return null
}

function nextAnimationFrame(frameWindow: Window = window): Promise<void> {
  return new Promise(resolve => frameWindow.requestAnimationFrame(() => resolve()))
}

function historyBack() {
  d2Reader.value.historyBack()
}

function historyForward() {
  d2Reader.value.historyForward()
}

function updateCurrentLocation(location: Locator): Promise<Locator> {
  // handle history
  historyCanGoBack.value = (d2Reader.value.historyCurrentIndex ?? 0) > 0
  historyCanGoForward.value = (d2Reader.value.historyCurrentIndex ?? 0) < (d2Reader.value.history?.length ?? 0) - 1

  markProgress(location)
  currentLocation.value = location
  jumpReturnTarget.value = jumpHistory.onLocationObserved(location)
  return new Promise(function (resolve, _) {
    resolve(location)
  })
}

function updatePositionInfo(location: Locator) {
  progressionPage.value = location.displayInfo?.resourceScreenIndex
  progressionPageCount.value = location.displayInfo?.resourceScreenCount
}

function updateChapterInfo(title?: string) {
  progressionTitle.value = title
}

function updateDirection(dir: string) {
  effectiveDirection.value = dir
}

function appearanceClass(suffix?: string): string {
  let c = appearance.value.replace('readium-', '').replace('-on', '').replace('default', 'day')
  if (suffix) c += `-${suffix}`
  return c
}

function goToEntry(tocEntry: TocEntry) {
  const locator = tocEntryToLocator(tocEntry)
  if (locator === undefined) return

  jumpReturnTarget.value = jumpHistory.recordJump(currentLocation.value, tocEntry.href)
  requestedChapterHref = tocEntry.href
  const generation = readerLoadGeneration
  void Promise.resolve(d2Reader.value.goTo(locator)).catch(error => reportContentFailure(error, generation))
  showToc.value = false
  showToolbars.value = false
}

function returnToJumpOrigin(): void {
  const target = jumpHistory.consumeReturn()
  jumpReturnTarget.value = null
  if (!target) return
  const generation = readerLoadGeneration
  void Promise.resolve(d2Reader.value.goTo(target)).catch(error => reportContentFailure(error, generation))
}

function dismissJumpReturn(): void {
  jumpHistory.dismiss()
  jumpReturnTarget.value = null
}

function tocEntryToLocator(tocEntry: TocEntry): Locator | undefined {
  if (tocEntry.href === undefined) {
    return undefined
  }

  const hashIndex = tocEntry.href.indexOf('#')
  if (hashIndex < 0) {
    return {
      href: tocEntry.href,
      locations: {
        progression: 0,
      } as Locations,
    } as Locator
  }

  return {
    href: tocEntry.href.substring(0, hashIndex),
    locations: {
      fragment: tocEntry.href.substring(hashIndex + 1),
    } as Locations,
  } as Locator
}

function closeDialog() {
  if (footnoteTrigger.value) { closeFootnote(); return }
  if (showToc.value) {
    showToc.value = false
    return
  }
  if (showSettings.value) {
    showSettings.value = false
    return
  }
  if (showToolbars.value) {
    showToolbars.value = false
    return
  }
  closeBook()
}

async function closeBook() {
  disposeReaderNavigation()
    await externalFunctions.closeBook()
}

function cycleViewingTheme() {
  const i = (appearances.value.map(x => x.value).indexOf(settings.appearance) + 1) % appearances.value.length
  const newValue = appearances.value[i]
  appearance.value = newValue.value
  const text = t(newValue.text)
  sendNotification(`${t('epubreader.settings.viewing_theme')}: ${text}`)
}

function changeLayout(scroll: boolean) {
  verticalScroll.value = scroll
  const text = scroll ? t('epubreader.settings.layout_scroll') : t('epubreader.settings.layout_paginated')
  sendNotification(`${t('epubreader.settings.layout')}: ${text}`)
}

function cyclePagination() {
  if (verticalScroll.value) {
    columnCount.value = 'auto'
    changeLayout(false)
  } else {
    const i = (columnCounts.value.map(x => x.value).indexOf(settings.columnCount) + 1) % columnCounts.value.length
    const newValue = columnCounts.value[i]
    columnCount.value = newValue.value
    const text = t(newValue.text)
    sendNotification(`${t('epubreader.settings.column_count')}: ${text}`)
  }
}

function changeFontSize(increase: boolean) {
  fontSize.value += increase ? 10 : -10
}

function sendNotification(message: string, timeout: number = 4000) {
  notification.timeout = timeout
  notification.message = message
  notification.enabled = true
}

async function markProgress(location: Locator) {
  if (incognito.value) return
  try {
    await externalFunctions.bookUpdateProgression(bookId.value, createR2Progression(location))
  } catch (error) {
    // A provisional first locator can be emitted before the reader has stable location data.
    // The next location update will retry without breaking the reader's Promise chain.
    console.warn('Unable to persist the current EPUB location', error)
  }
  // debounce(() => {
  //   if (!incognito.value) {
  //     externalFunctions.bookUpdateProgression(bookId.value, createR2Progression(location))
  //   }
  // }, 500)
}

</script>
<style src="@d-i-t-a/reader/dist/reader.css"/>
<style scoped>
.footnote-card { background: var(--komelia-reader-paper, #fff); color: var(--komelia-reader-ink, #252525); }
.footnote-text { max-height: min(55vh, 26rem); overflow: auto; overscroll-behavior: contain;
  white-space: pre-line; overflow-wrap: anywhere; }
.settings {
  z-index: 2;
}

.full-height {
  height: 100%;
}

.full-width {
  width: 100%;
}

.sepia-bg {
  background-color: #faf4e8;
}

.sepia {
  color: #5B5852;
}

.day-bg {
  background-color: #fff;
}

.day {
  color: #5B5852;
}

.night-bg {
  background-color: #000000;
}

.night {
  color: #DADADA;
}

.day-reader-paper { --komelia-reader-paper: #ffffff; --komelia-reader-ink: #5B5852; }
.sepia-reader-paper { --komelia-reader-paper: #faf4e8; --komelia-reader-ink: #5B5852; }
.night-reader-paper { --komelia-reader-paper: #000; --komelia-reader-ink: #dadada; }

.hidden {
  display: none !important;
}

.reader-loading-overlay {
  position: fixed;
  inset: 0;
  z-index: 13;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  font-size: 0.95rem;
}

@media (prefers-reduced-motion: reduce) {
  .reader-loading-overlay {
    transition: none !important;
  }
}

.komelia-micro-status {
  position: fixed;
  inset: 0;
  z-index: 4;
  pointer-events: none;
  user-select: none;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: calc(env(safe-area-inset-top, 0px) + 6px) 14px calc(env(safe-area-inset-bottom, 0px) + 6px);
  font-size: 11px;
  line-height: 1.25;
  font-variant-numeric: tabular-nums;
}

.komelia-micro-top {
  display: flex;
  justify-content: flex-start;
  max-width: 78vw;
}

.komelia-micro-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.komelia-micro-pill {
  display: inline-block;
  max-width: 100%;
  padding: 2px 8px;
  border-radius: 999px;
  opacity: 0.78;
  color: var(--komelia-reader-ink, inherit);
  background: color-mix(in srgb, var(--komelia-reader-paper, #ffffff) 78%, transparent);
  backdrop-filter: blur(6px);
}

.komelia-jump-return-wrap {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  z-index: 12;
}

.komelia-jump-return-pill {
  display: inline-flex;
  align-items: center;
  border-radius: 999px;
  background: rgba(18, 22, 29, 0.86);
  color: #f4f7fb;
  border: 1px solid rgba(255, 255, 255, 0.16);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.28);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
}

.komelia-jump-return-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 8px 8px 14px;
  font-size: 13px;
  font-weight: 500;
  background: transparent;
  border: 0;
  color: inherit;
  cursor: pointer;
  white-space: nowrap;
}

.komelia-jump-dismiss-btn {
  display: inline-grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: 0;
  background: transparent;
  color: rgba(244, 247, 251, 0.72);
  cursor: pointer;
  border-radius: 999px;
}
</style>

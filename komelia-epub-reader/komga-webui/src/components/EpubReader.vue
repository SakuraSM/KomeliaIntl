<template>
  <div id="root" :key="bookId" :class="appearanceClass('reader-paper')">
    <v-slide-y-transition>
      <epub-reader-toolbar
          v-if="showToolbars"
          :title="series?.metadata?.title || book?.metadata?.title || ''"
          :paper-title="book?.metadata?.title"
          :subtitle="series?.metadata?.title ? book?.metadata?.title : undefined"
          :has-navigation="true"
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
          @pointerdown.stop
          @touchstart.stop
          @touchend.stop
          @click.stop
      >
        <v-btn data-komelia-reader-progress-detail icon :disabled="readerLoading || siblings?.previous.status === SiblingStatus.Loading"
               :aria-label="t('epubreader.previous_book')" @click="previousBook">
          <v-icon :icon="mdiUndo"/>
        </v-btn>

        <v-spacer/>

        <v-btn
            icon
            :disabled="bottomNavState.leftDisabled"
            :aria-label="t(BOTTOM_NAV_ARIA_KEYS[bottomNavState.leftAction])"
            :title="t(BOTTOM_NAV_ARIA_KEYS[bottomNavState.leftAction])"
            @click="executeBottomNavAction(bottomNavState.leftAction)"
        >
          <v-icon :icon="mdiChevronLeft"/>
        </v-btn>

        <span v-if="verticalScroll" data-komelia-reader-progress-detail class="mx-2" style="font-size: 0.85em">
          {{ progressionTotalPercentage }}
        </span>
        <button
            type="button"
            class="komelia-bottom-progress-btn"
            :aria-label="t('epubreader.open_toc')"
            :title="progressionTitle || t('epubreader.current_chapter')"
            @click="openTocFromBottomBar"
        >
          <span data-komelia-reader-progress-summary>
            {{ progressionTitle || t('epubreader.current_chapter') }} · {{ progressionTotalPercentage }}
          </span>
        </button>

        <v-btn
            icon
            :disabled="bottomNavState.rightDisabled"
            :aria-label="t(BOTTOM_NAV_ARIA_KEYS[bottomNavState.rightAction])"
            :title="t(BOTTOM_NAV_ARIA_KEYS[bottomNavState.rightAction])"
            @click="executeBottomNavAction(bottomNavState.rightAction)"
        >
          <v-icon :icon="mdiChevronRight"/>
        </v-btn>

        <v-spacer/>

        <v-btn
            icon
            :aria-label="currentBookmark ? t('epubreader.bookmarks.remove') : t('epubreader.bookmarks.add')"
            :aria-pressed="Boolean(currentBookmark)"
            :title="currentBookmark ? t('epubreader.bookmarks.remove') : t('epubreader.bookmarks.add')"
            @click="toggleCurrentBookmark"
        >
          <v-icon :icon="currentBookmark ? mdiBookmark : mdiBookmarkOutline"/>
        </v-btn>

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
        <v-tab value="search">
          <v-icon :icon="mdiMagnify"/>
        </v-tab>
        <v-tab value="bookmarks" :aria-label="t('epubreader.bookmarks.tab_title')">
          <v-icon :icon="mdiBookmarkOutline"/>
        </v-tab>
        <v-tab value="notes">
          <v-icon :icon="mdiNoteText"/>
        </v-tab>
        <v-tab value="hasLandmarks" v-if="hasLandmarks">
          <v-icon :icon="mdiEiffelTower"/>
        </v-tab>
        <v-tab value="hasPageList" v-if="hasPageList">
          <v-icon :icon="mdiNumeric"/>
        </v-tab>
      </v-tabs>

      <v-tabs-window v-model="tab" class="komelia-drawer-tabs-window">
        <v-tabs-window-item value="hasToc" v-if="hasToc">
          <toc-list :toc="tableOfContents" @goto="goToEntry"/>
        </v-tabs-window-item>
        <v-tabs-window-item value="search">
          <div class="pa-4">
            <v-text-field
                v-model="searchQuery"
                :placeholder="t('epubreader.study.search_placeholder')"
                :prepend-inner-icon="mdiMagnify"
                variant="outlined"
                density="compact"
                clearable
                hide-details
            />
            <div class="text-caption mt-2 mb-3 opacity-70">
              <template v-if="searchIndexing">{{ t('epubreader.study.search_indexing') }}</template>
              <template v-else-if="searchQuery.trim()">
                {{ searchResults.length ? t('epubreader.study.search_results', {count: searchResults.length}) : t('epubreader.study.no_results') }}
              </template>
              <template v-else>{{ t('epubreader.study.search_hint') }}</template>
            </div>
            <v-list v-if="searchResults.length" density="comfortable" class="bg-transparent pa-0">
              <v-list-item
                  v-for="result in searchResults"
                  :key="result.id"
                  rounded="lg"
                  class="mb-1"
                  @click="goToSearchResult(result)"
              >
                <v-list-item-subtitle class="text-caption mb-1">{{ result.chapterTitle }}</v-list-item-subtitle>
                <div class="text-body-2">
                  <span class="opacity-70">{{ result.snippetBefore }}</span>
                  <mark class="komelia-search-snippet-mark">{{ result.snippetMatch }}</mark>
                  <span class="opacity-70">{{ result.snippetAfter }}</span>
                </div>
              </v-list-item>
            </v-list>
          </div>
        </v-tabs-window-item>
        <v-tabs-window-item value="bookmarks">
          <div class="pa-4">
            <div class="d-flex align-center justify-space-between ga-2 mb-3">
              <span class="text-body-2">
                {{ bookBookmarks.length ? t('epubreader.bookmarks.count', {count: bookBookmarks.length}) : t('epubreader.bookmarks.empty') }}
              </span>
              <v-btn
                  size="small"
                  variant="tonal"
                  :prepend-icon="currentBookmark ? mdiBookmark : mdiBookmarkOutline"
                  @click="toggleCurrentBookmark"
              >
                {{ currentBookmark ? t('epubreader.bookmarks.remove') : t('epubreader.bookmarks.add') }}
              </v-btn>
            </div>
            <v-list v-if="bookBookmarks.length" density="comfortable" class="bg-transparent pa-0">
              <v-list-item
                  v-for="bm in bookBookmarks"
                  :key="bm.id"
                  rounded="lg"
                  class="komelia-note-item mb-2"
              >
                <div class="d-flex ga-3 py-1 cursor-pointer" @click="goToBookmark(bm)">
                  <v-icon :icon="mdiBookmark" size="18" color="primary" class="mt-1 flex-shrink-0"/>
                  <div class="flex-grow-1" style="min-width: 0">
                    <div class="text-body-2 font-weight-medium">{{ bm.label || bm.chapterTitle || bm.chapterHref }}</div>
                    <div v-if="bm.excerpt" class="text-caption komelia-note-quote mt-1">{{ bm.excerpt }}</div>
                    <div class="text-caption opacity-60 mt-1">
                      <template v-if="typeof bm.progression === 'number'">
                        {{ Math.round(bm.progression * 100) }}%
                      </template>
                      <template v-else-if="bm.characterOffset">
                        #{{ bm.characterOffset }}
                      </template>
                    </div>
                  </div>
                </div>
                <div class="d-flex justify-end mt-1">
                  <v-btn size="small" variant="text" color="error" :prepend-icon="mdiDelete" @click="deleteBookmark(bm)">
                    {{ t('epubreader.bookmarks.delete') }}
                  </v-btn>
                </div>
              </v-list-item>
            </v-list>
          </div>
        </v-tabs-window-item>
        <v-tabs-window-item value="notes">
          <div class="pa-4">
            <div class="d-flex align-center justify-space-between mb-3">
              <span class="text-body-2">
                {{ bookAnnotations.length ? t('epubreader.study.notes_count', {count: bookAnnotations.length}) : t('epubreader.study.no_notes_yet') }}
              </span>
              <v-btn
                  v-if="bookAnnotations.length"
                  size="small"
                  variant="tonal"
                  :prepend-icon="mdiExport"
                  @click="exportBookMarkdown"
              >
                {{ t('epubreader.study.export_markdown') }}
              </v-btn>
            </div>
            <v-list v-if="bookAnnotations.length" density="comfortable" class="bg-transparent pa-0">
              <v-list-item
                  v-for="ann in bookAnnotations"
                  :key="ann.id"
                  rounded="lg"
                  class="komelia-note-item mb-2"
              >
                <div class="d-flex ga-3 py-1 cursor-pointer" @click="goToAnnotation(ann)">
                  <span class="komelia-note-accent" :style="{backgroundColor: ann.color || '#facc15'}"/>
                  <div class="flex-grow-1" style="min-width: 0">
                    <div class="text-body-2 komelia-note-quote">{{ ann.quoteText }}</div>
                    <div v-if="ann.noteText" class="text-caption mt-1 komelia-note-body">{{ ann.noteText }}</div>
                    <div class="text-caption opacity-60 mt-1">
                      {{ ann.chapterTitle || ann.chapterHref }} · {{ t(`epubreader.study.style_${ann.style || 'highlight'}`) }}
                    </div>
                  </div>
                </div>
                <div class="d-flex justify-end ga-1 mt-1">
                  <v-btn size="small" variant="text" :prepend-icon="mdiPencil" @click="openEditNoteDialog(ann)">
                    {{ t('epubreader.study.edit') }}
                  </v-btn>
                  <v-btn size="small" variant="text" color="error" :prepend-icon="mdiDelete" @click="deleteAnnotation(ann)">
                    {{ t('epubreader.study.delete') }}
                  </v-btn>
                </div>
              </v-list-item>
            </v-list>
          </div>
        </v-tabs-window-item>
        <v-tabs-window-item value="hasLandmarks" v-if="hasLandmarks">
          <toc-list :toc="landmarks" @goto="goToEntry"/>
        </v-tabs-window-item>
        <v-tabs-window-item value="hasPageList" v-if="hasPageList">
          <toc-list :toc="pageList" @goto="goToEntry"/>
        </v-tabs-window-item>
      </v-tabs-window>
    </v-navigation-drawer>

    <v-dialog :model-value="!!failedExit" persistent max-width="420">
      <v-card>
        <v-card-text role="alert">{{ t('epubreader.progress_save_failed') }}</v-card-text>
        <v-card-actions class="flex-wrap">
          <v-btn @click="failedExit = null">{{ t('common.close') }}</v-btn>
          <v-btn @click="resumeExit(true)">{{ t('epubreader.exit_without_saving') }}</v-btn>
          <v-btn @click="resumeExit(false)">{{ t('epubreader.retry_save') }}</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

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

    <div
        id="D2Reader-Container"
        ref="d2ContainerRef"
        class="komelia-d2-container"
        :class="appearanceClass('bg')"
        :style="{
          '--komelia-micro-header-gap': immersionState.statusBarEnabled ? '24px' : '0px',
          '--komelia-micro-footer-gap': immersionState.statusBarEnabled ? '26px' : '0px',
          height: lockedD2ContainerHeight ?? undefined,
        }"
    >
      <main
          tabindex=-1
          id="iframe-wrapper"
          class="komelia-iframe-wrapper"
          :style="readerContainerMotionStyle"
          @click="clickThrough"
          @touchstart="touchStart"
          @touchmove.passive="touchMove"
          @touchcancel="touchCancel"
          @touchend="touchEnd"
          @wheel.passive="externalFunctions.reportReaderActivity()"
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
            {{ t('epubreader.page_of', {page: progressionPage, count: progressionPageCount}) }} · {{ progressionTotalPercentage }} · {{ chapterRemainingLabel }}
          </template>
          <template v-else>
            {{ progressionTotalPercentage }} · {{ chapterRemainingLabel }}
          </template>
        </span>
        <span class="komelia-micro-pill" v-if="microDeviceMeta">{{ microDeviceMeta }}</span>
      </div>
    </div>

    <div
        v-if="pullBookmarkState.active && !showToc"
        class="komelia-pull-bookmark-pill"
        :class="{'is-armed': pullBookmarkState.armed, 'is-reduced-motion': prefersReducedMotion()}"
        :style="{top: `calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + ${Math.round(Math.min(36, 12 + pullBookmarkState.deltaY * 0.25))}px)`}"
        aria-live="polite"
    >
      {{
        pullBookmarkState.armed
          ? (currentBookmark ? t('epubreader.bookmarks.release_remove') : t('epubreader.bookmarks.release_add'))
          : t('epubreader.bookmarks.pull_hint')
      }}
    </div>

    <div
        v-if="jumpReturnTarget && !showToc"
        data-komelia-study-ui
        class="komelia-jump-return-wrap"
        :style="{bottom: showToolbars ? '74px' : '38px'}"
        @pointerdown.stop
        @touchstart.stop
        @touchmove.stop
        @touchend.stop
        @click.stop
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

    <div
        v-if="selectionToolbar && !activeMarkPopover && !noteDialogOpen && !showToc && !showSettings && !showHelp && !footnoteTrigger"
        data-komelia-study-ui
        class="komelia-selection-toolbar"
        :style="selectionToolbarStyle"
        role="toolbar"
        :aria-label="t('epubreader.study.edit_note_title')"
        @pointerdown.stop
        @touchstart.stop
        @touchmove.stop
        @touchend.stop
        @click.stop
    >
      <div class="komelia-selection-palette">
        <div class="komelia-color-row">
          <button
              v-for="swatch in ANNOTATION_COLORS"
              :key="swatch.value"
              type="button"
              class="komelia-color-swatch"
              :class="{active: activeHighlightColor === swatch.value}"
              :style="{backgroundColor: swatch.value}"
              :aria-label="swatch.label"
              @click="activeHighlightColor = swatch.value"
          />
        </div>
        <div class="komelia-style-row">
          <button
              v-for="styleOpt in ANNOTATION_STYLES"
              :key="styleOpt"
              type="button"
              class="komelia-style-chip"
              :class="{active: activeHighlightStyle === styleOpt}"
              @click="activeHighlightStyle = styleOpt"
          >
            {{ t(`epubreader.study.style_${styleOpt}`) }}
          </button>
        </div>
      </div>
      <div class="komelia-selection-actions">
        <button type="button" class="komelia-sel-btn primary" @click="highlightCurrentSelection">
          <v-icon :icon="mdiFormatColorHighlight" size="16"/>
          <span>{{ t('epubreader.study.highlight') }}</span>
        </button>
        <button type="button" class="komelia-sel-btn" @click="openSelectionNoteDialog(false)">
          <v-icon :icon="mdiPencil" size="15"/>
          <span>{{ t('epubreader.study.write_note') }}</span>
        </button>
        <button type="button" class="komelia-sel-btn icon" :aria-label="t('epubreader.study.quote_card')" @click="openSelectionNoteDialog(true)">
          <v-icon :icon="mdiImage" size="16"/>
        </button>
        <button type="button" class="komelia-sel-btn icon" :aria-label="t('epubreader.study.copy')" @click="copyCurrentSelection">
          <v-icon :icon="mdiContentCopy" size="16"/>
        </button>
        <button type="button" class="komelia-sel-btn icon" :aria-label="t('epubreader.study.cancel')" @click="clearIframeSelection">
          <v-icon :icon="mdiClose" size="16"/>
        </button>
      </div>
    </div>

    <Teleport to="body">
      <template v-if="activeMarkPopover && !noteDialogOpen">
        <div
            class="komelia-mark-popover-backdrop"
            data-komelia-study-ui
            @pointerdown.stop
            @touchstart.stop
            @touchmove.stop
            @touchend.stop
            @click.stop="closeMarkPopover"
        />
        <div
            class="komelia-mark-popover"
            :class="[`is-${noteCardTheme}`]"
            :style="markPopoverStyle"
            data-komelia-study-ui
            role="dialog"
            :aria-label="t('epubreader.study.mark_actions')"
            @pointerdown.stop
            @touchstart.stop
            @touchmove.stop
            @touchend.stop
            @click.stop
        >
          <button
              v-if="activeMarkPopover.annotation.noteText?.trim()"
              type="button"
              class="komelia-mark-popover-note"
              @click="openNoteModalFromPopover(false)"
          >
            <span
                class="komelia-note-quote-bar"
                :style="{backgroundColor: activeMarkPopover.annotation.color || '#facc15'}"
            />
            <p class="komelia-mark-popover-note-text">{{ activeMarkPopover.annotation.noteText }}</p>
          </button>

          <div class="komelia-note-style-controls">
            <div class="komelia-note-swatch-row">
              <button
                  v-for="swatch in ANNOTATION_COLORS"
                  :key="swatch.value"
                  type="button"
                  class="komelia-note-swatch"
                  :class="{'is-selected': (activeMarkPopover.annotation.color || '#facc15').toLowerCase() === swatch.value.toLowerCase()}"
                  :style="{backgroundColor: swatch.value}"
                  :aria-label="swatch.label"
                  :aria-pressed="(activeMarkPopover.annotation.color || '#facc15').toLowerCase() === swatch.value.toLowerCase()"
                  @click="updateMarkPopoverStyle({color: swatch.value})"
              >
                <svg
                    v-if="(activeMarkPopover.annotation.color || '#facc15').toLowerCase() === swatch.value.toLowerCase()"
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
                  :class="{'is-selected': (activeMarkPopover.annotation.style || 'highlight') === styleOpt}"
                  :aria-pressed="(activeMarkPopover.annotation.style || 'highlight') === styleOpt"
                  @click="updateMarkPopoverStyle({style: styleOpt})"
              >
                {{ t(`epubreader.study.style_${styleOpt}`) }}
              </button>
            </div>
          </div>

          <div class="komelia-mark-popover-actions">
            <button
                type="button"
                class="komelia-mark-popover-action is-primary"
                @click="openNoteModalFromPopover(false)"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiPencil" fill="currentColor"/>
              </svg>
              <span>{{ activeMarkPopover.annotation.noteText?.trim() ? t('epubreader.study.edit_note') : t('epubreader.study.add_note') }}</span>
            </button>
            <button
                type="button"
                class="komelia-mark-popover-action is-icon"
                :aria-label="t('epubreader.study.quote_card')"
                :title="t('epubreader.study.quote_card')"
                @click="openNoteModalFromPopover(true)"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiImage" fill="currentColor"/>
              </svg>
            </button>
            <button
                type="button"
                class="komelia-mark-popover-action is-icon"
                :aria-label="t('epubreader.study.copy')"
                :title="t('epubreader.study.copy')"
                @click="copyPopoverQuote"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiContentCopy" fill="currentColor"/>
              </svg>
            </button>
            <button
                type="button"
                class="komelia-mark-popover-action is-icon is-danger"
                :aria-label="t('epubreader.study.delete')"
                :title="t('epubreader.study.delete')"
                @click="deletePopoverAnnotation"
            >
              <svg viewBox="0 0 24 24" class="komelia-note-icon-svg-sm" aria-hidden="true">
                <path :d="mdiDelete" fill="currentColor"/>
              </svg>
            </button>
          </div>
        </div>
      </template>
    </Teleport>

    <annotation-note-dialog
        v-model="noteDialogOpen"
        :busy="studyBusy"
        :annotation="editingAnnotation"
        :is-new="noteIsNew"
        :book-title="book?.metadata?.title || ''"
        :card-theme="noteCardTheme"
        :initial-show-card="noteShowCard"
        @save="saveNoteDialog"
        @delete="deleteAnnotation"
        @copy-quote="copyTextWithToast"
        @share-image="shareQuoteCardImage"
        @save-image="saveQuoteCardImage"
    />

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
        :typography-state="typographyState"
        @update-immersion="applyImmersionPatch"
        @update-typography="applyTypographyPatch"
    />

    <Teleport to="body">
      <Transition name="komelia-komga-toast-fade">
        <div
            v-if="notification.enabled"
            class="komelia-komga-toast"
            :class="[`is-${noteCardTheme}`, {'has-toolbar': showToolbars}]"
            role="status"
            aria-live="polite"
        >
          {{ notification.message }}
        </div>
      </Transition>
    </Teleport>

    <shortcut-help-dialog
        v-model="showHelp"
        :shortcuts="shortcutsHelp"
    />
  </div>
</template>

<script setup lang="ts">
import {useI18n} from 'vue-i18n'
import {computed, ComputedRef, nextTick, onBeforeUnmount, onMounted, reactive, Ref, ref, watch} from 'vue'
import {
  applyImeBottomInset,
  createViewportGuard,
  parseImeBottomCommand,
  refreshChromeAppearance,
  shouldSuppressImeViewportResize,
} from '../../../shared/chrome-appearance.mjs'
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
import AnnotationNoteDialog from '@/components/AnnotationNoteDialog.vue'
import '../../../shared/note-modal.css'
import {navigateChapterAtScrollBoundary, setupChapterScrollNavigation} from '@/functions/chapterScrollNavigation'
import {BookSiblingState, BookSiblings, SiblingStatus} from '@/functions/bookSiblingState'
import {ReadingProgressWriter} from '@/functions/readingProgress'
import {createR2Progression, r2ProgressionToReadingPosition} from '@/functions/readium'
import {useDisplay, useRtl} from "vuetify";
import {EpubReaderSettings} from "@/types/epub-reader-settings";
import {externalFunctions} from "@/main"
import type {
  EpubDeviceStatus,
  EpubImmersionPatch,
  EpubImmersionState,
  KomgaReaderAnnotationDto,
  KomgaReaderBookmarkDto,
} from "@/external"
import {KomgaJumpHistory} from '@/functions/jumpHistory'
import {watchNativeExit} from '../../../shared/native-exit'
import {
  createPullDownBookmarkRecognizer,
  extractReadableExcerpt,
  findMatchingBookmark,
} from '../../../shared/bookmarks.mjs'
import {listenForFootnotes} from '@/functions/footnote'
import {loadPublicationContent} from '@/functions/publicationContent'
import {
  applyIframeTypography,
  listenForIframeStudyEvents,
  renderIframeAnnotations,
  resolveIframeChapterHref,
  scrollMarkIntoView,
  type IframeMarkClickInfo,
  type IframeSelectionInfo,
} from '@/functions/iframeStudy'
import {
  resolveBottomNavigationState,
  type BottomNavAction,
} from '@/functions/bottomNavigation'
import {
  extractPlainTextFromXhtml,
  searchChapterSources,
  type KomgaBookSearchResult,
  type KomgaSearchChapterSource,
} from '@/functions/epubSearch'
import {
  ANNOTATION_COLORS,
  ANNOTATION_STYLES,
  computeFloatingPopoverPosition,
  selectionToolbarGap,
  getStudyNavigationSuppressUntil,
  normalizeChapterHref,
  setStudyInteractionActive,
  setStudyNavigationCooldown,
  shouldBlockReaderNavigation,
  type AnnotationStyle,
} from '../../../shared/annotation-utils.mjs'
import {
  DEFAULT_TYPOGRAPHY_STATE,
  normalizeTypographyState,
  type EpubTypographyPatch,
  type EpubTypographyState,
} from '../../../shared/typography.mjs'
import {
  AdaptiveSpeedTracker,
  DEFAULT_SPEED_STORAGE_KEY,
  countReadableUnits,
  estimateChapterRemainingMinutes,
  extractReadableText,
  formatChapterRemainingLabel,
} from '../../../shared/reading-estimate.mjs'
import {
  mdiBookmark,
  mdiBookmarkOutline,
  mdiCheck,
  mdiChevronLeft,
  mdiChevronRight,
  mdiClose,
  mdiContentCopy,
  mdiDelete,
  mdiEiffelTower,
  mdiExport,
  mdiFormatColorHighlight,
  mdiImage,
  mdiMagnify,
  mdiNoteText,
  mdiNumeric,
  mdiPencil,
  mdiRedo,
  mdiTableOfContents,
  mdiUndo
} from '@mdi/js'

const bookId = ref('')
const {t, locale} = useI18n()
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
const chapterSpeedTracker = new AdaptiveSpeedTracker({storageKey: DEFAULT_SPEED_STORAGE_KEY})
const chapterUnitsCache = new Map<string, number>()
const chapterUnitsVersion = ref(0)
const trackedUnitsPerMin = ref(chapterSpeedTracker.getUnitsPerMinute())
let lastRemainingChapterKey = ''
let lastRemainingMinutes: number | null = null
let isReaderWindowFocused = typeof document === 'undefined' ? true : !document.hidden
let blurCheckTimer: number | undefined

function syncSpeedTrackerPauseState(): void {
  const hidden = typeof document !== 'undefined' && document.hidden
  if (hidden || !isReaderWindowFocused || hasAnyOverlayOrStudyUi.value || readerLoading.value) {
    chapterSpeedTracker.pause()
  } else {
    chapterSpeedTracker.resume()
  }
}

function handleVisibilityChange(): void {
  if (typeof document !== 'undefined' && !document.hidden && document.hasFocus()) {
    isReaderWindowFocused = true
  }
  syncSpeedTrackerPauseState()
}

function handleWindowBlur(): void {
  // Focusing the Readium iframe fires blur on the parent window while document.hasFocus() stays true.
  if (blurCheckTimer !== undefined) {
    window.clearTimeout(blurCheckTimer)
  }
  blurCheckTimer = window.setTimeout(() => {
    blurCheckTimer = undefined
    if (typeof document !== 'undefined' && document.hasFocus()) {
      return
    }
    isReaderWindowFocused = false
    syncSpeedTrackerPauseState()
  }, 0)
}

function handleWindowFocus(): void {
  if (blurCheckTimer !== undefined) {
    window.clearTimeout(blurCheckTimer)
    blurCheckTimer = undefined
  }
  isReaderWindowFocused = true
  syncSpeedTrackerPauseState()
}
const typographyState = reactive<EpubTypographyState>({...DEFAULT_TYPOGRAPHY_STATE})
const bookAnnotations = ref<KomgaReaderAnnotationDto[]>([])
const bookBookmarks = ref<KomgaReaderBookmarkDto[]>([])
const pullBookmarkRecognizer = createPullDownBookmarkRecognizer()
const pullBookmarkState = reactive({active: false, deltaY: 0, progress: 0, armed: false})
let activePullSource: 'parent' | 'iframe' | null = null
let removeIframePullListeners: (() => void)[] = []
const selectionToolbar = ref<IframeSelectionInfo | undefined>()
const activeMarkPopover = ref<{
  annotation: KomgaReaderAnnotationDto
  rect: IframeMarkClickInfo['rect']
} | null>(null)
const activeHighlightColor = ref('#facc15')
const activeHighlightStyle = ref<AnnotationStyle>('highlight')
const noteDialogOpen = ref(false)
const editingAnnotation = ref<KomgaReaderAnnotationDto | null>(null)
const noteIsNew = ref(false)
const noteShowCard = ref(false)
const searchQuery = ref('')
const searchIndexing = ref(false)
const indexedChapterSources = ref<KomgaSearchChapterSource[]>([])
const publicationOrderHrefs = ref<string[]>([])
const activeSearchHighlight = ref<string | undefined>()
let cachedServerUrl = ''
let indexedBookId = ''
let pendingFocusAnnotationId: string | undefined
let lastRenderedStudyDoc: Document | undefined
let lastRenderedStudyHref = ''
let removeStudyListeners: (() => void)[] = []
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

function resolveKomgaChapterProgress(location: Locator | undefined): {
  chapterKey: string
  totalUnits: number
  readUnits: number
  displayReadUnits: number
  reliable: boolean
} {
  const doc = getReaderContentDocument()
  const rawHref = location?.href || doc?.baseURI || ''
  const normalizedHref = rawHref ? normalizeChapterHref(rawHref) : ''
  const chapterKey = normalizedHref ? `${bookId.value}:${normalizedHref}` : ''
  let totalUnits = chapterKey ? (chapterUnitsCache.get(chapterKey) ?? 0) : 0
  if (chapterKey && totalUnits <= 0 && doc?.body) {
    const text = extractReadableText(doc.body)
    const counted = countReadableUnits(text).totalEffectiveUnits
    if (counted > 0) {
      totalUnits = counted
      chapterUnitsCache.set(chapterKey, counted)
    }
  }
  const locProg = location?.locations?.progression
  let rawFraction: number | null = null
  if (typeof locProg === 'number' && Number.isFinite(locProg)) {
    rawFraction = Math.min(1, Math.max(0, locProg))
  } else if (
    !verticalScroll.value &&
    typeof progressionPage.value === 'number' &&
    typeof progressionPageCount.value === 'number' &&
    progressionPageCount.value > 0
  ) {
    rawFraction = Math.min(1, Math.max(0, (progressionPage.value - 1) / progressionPageCount.value))
  }
  if (!chapterKey || totalUnits <= 0 || rawFraction === null) {
    return {chapterKey, totalUnits: 0, readUnits: 0, displayReadUnits: 0, reliable: false}
  }
  let displayFraction = rawFraction
  if (
    !verticalScroll.value &&
    typeof progressionPage.value === 'number' &&
    typeof progressionPageCount.value === 'number' &&
    progressionPageCount.value > 1 &&
    progressionPage.value >= progressionPageCount.value
  ) {
    // D2Reader reports the start offset of the final screen; adjust display only without skewing speed sampling.
    displayFraction = Math.max(rawFraction, (progressionPageCount.value - 0.5) / progressionPageCount.value)
  }
  return {
    chapterKey,
    totalUnits,
    readUnits: totalUnits * rawFraction,
    displayReadUnits: totalUnits * displayFraction,
    reliable: true,
  }
}

const chapterRemainingEstimate = computed(() => {
  void chapterUnitsVersion.value
  const metrics = resolveKomgaChapterProgress(currentLocation.value)
  const previousMinutes = metrics.chapterKey && metrics.chapterKey === lastRemainingChapterKey
    ? lastRemainingMinutes
    : null
  const minutes = estimateChapterRemainingMinutes({
    totalUnits: metrics.totalUnits,
    readUnits: metrics.displayReadUnits,
    unitsPerMin: trackedUnitsPerMin.value,
    reliable: metrics.reliable,
    previousMinutes,
  })
  return {
    chapterKey: metrics.chapterKey,
    reliable: metrics.reliable,
    minutes,
  }
})

const chapterRemainingLabel = computed(() =>
  formatChapterRemainingLabel(chapterRemainingEstimate.value.minutes, locale.value)
)

const searchResults = computed<KomgaBookSearchResult[]>(() =>
  searchChapterSources(indexedChapterSources.value, searchQuery.value)
)

const currentBookmark = computed<KomgaReaderBookmarkDto | null>(() => {
  const loc = currentLocation.value
  if (!loc?.href) return null
  return findMatchingBookmark(bookBookmarks.value, {
    chapterHref: loc.href,
    progression: loc.locations?.progression ?? null,
  })
})

function getSafeAreaInsets(): {safeTop: number; safeBottom: number} {
  if (typeof document === 'undefined') return {safeTop: 0, safeBottom: 0}
  const styles = getComputedStyle(document.documentElement)
  const safeTop = Number.parseFloat(styles.getPropertyValue('--komelia-safe-top')) || 0
  const safeBottom = Number.parseFloat(styles.getPropertyValue('--komelia-safe-bottom')) || 0
  return {safeTop, safeBottom}
}

const selectionToolbarStyle = computed(() => {
  const sel = selectionToolbar.value
  if (!sel) return {}
  const {safeTop, safeBottom} = getSafeAreaInsets()
  const pos = computeFloatingPopoverPosition({
    anchorRect: sel.rect,
    viewportWidth: width.value,
    viewportHeight: height.value,
    popoverWidth: Math.min(328, Math.max(240, width.value - 24)),
    popoverHeight: 96,
    safeTop,
    safeBottom,
    margin: 12,
    gap: selectionToolbarGap(),
  })
  return {left: `${pos.left}px`, top: `${pos.top}px`}
})

const markPopoverStyle = computed(() => {
  const popover = activeMarkPopover.value
  if (!popover) return {}
  const {safeTop, safeBottom} = getSafeAreaInsets()
  const hasNote = Boolean(popover.annotation.noteText?.trim())
  const pos = computeFloatingPopoverPosition({
    anchorRect: popover.rect,
    viewportWidth: width.value,
    viewportHeight: height.value,
    popoverWidth: Math.min(336, Math.max(240, width.value - 24)),
    popoverHeight: hasNote ? 220 : 148,
    safeTop,
    safeBottom,
    margin: 12,
    gap: 12,
  })
  return {left: `${pos.left}px`, top: `${pos.top}px`}
})

const noteCardTheme = computed<'light' | 'sepia' | 'dark'>(() =>
  appearance.value.includes('night') ? 'dark' : appearance.value.includes('sepia') ? 'sepia' : 'light',
)

interface D2ReaderNavigatorInternals {
  updatePositionInfo?: (save?: boolean) => Promise<void> | void
  checkResourcePosition?: () => void
}

const DEFAULT_NOTIFICATION_TIMEOUT_MS = 2200
const BOTTOM_NAV_ARIA_KEYS: Record<BottomNavAction, string> = {
  previous_chapter: 'epubreader.previous_chapter',
  next_chapter: 'epubreader.next_chapter',
  previous_page: 'epubreader.shortcuts.previous',
  next_page: 'epubreader.shortcuts.next',
}

let notificationTimer: number | undefined
let pendingFocusResnapRafId: number | undefined

function cancelPendingFocusResnap(): void {
  if (pendingFocusResnapRafId !== undefined) {
    cancelAnimationFrame(pendingFocusResnapRafId)
    pendingFocusResnapRafId = undefined
  }
}

function syncD2ReaderPosition(): void {
  const reader = d2Reader.value as unknown as {navigator?: D2ReaderNavigatorInternals} | undefined
  const navigatorInternals = reader?.navigator
  navigatorInternals?.checkResourcePosition?.()
  void navigatorInternals?.updatePositionInfo?.(false)
}

function findFocusMarkElement(
  doc: Document,
  target: {annotationId?: string; isSearch?: boolean},
): HTMLElement | null {
  if (target.annotationId) {
    const marks = doc.querySelectorAll<HTMLElement>('[data-reader-mark-id]')
    for (const mark of Array.from(marks)) {
      if (mark.dataset.readerMarkId === target.annotationId) {
        return mark
      }
    }
    return null
  }
  if (target.isSearch) {
    return doc.querySelector<HTMLElement>('[data-komelia-search-mark]')
  }
  return null
}

function schedulePaginatedFocusResnap(target: {annotationId?: string; isSearch?: boolean}): void {
  cancelPendingFocusResnap()
  if (verticalScroll.value) {
    return
  }
  pendingFocusResnapRafId = requestAnimationFrame(() => {
    pendingFocusResnapRafId = undefined
    if (verticalScroll.value) {
      return
    }
    const doc = getReaderContentDocument()
    if (!doc) {
      return
    }
    const mark = findFocusMarkElement(doc, target)
    if (!mark) {
      return
    }
    scrollMarkIntoView(doc, mark, {isPaginated: true, isRtl: effectiveRtl.value})
    syncD2ReaderPosition()
  })
}

function applyIframeStudyState(): void {
  const doc = getReaderContentDocument()
  if (!doc) return
  applyIframeTypography(doc, typographyState)
  const href = resolveIframeChapterHref({
    d2LocatorHref: d2Reader.value?.currentLocator?.href,
    documentBaseUri: doc.baseURI,
    currentLocationHref: currentLocation.value?.href,
    requestedChapterHref,
  })
  const focusId = pendingFocusAnnotationId
  const searchText = activeSearchHighlight.value
  const focused = renderIframeAnnotations(
    doc,
    bookAnnotations.value,
    href,
    searchText,
    focusId,
    {
      isPaginated: !verticalScroll.value,
      isRtl: effectiveRtl.value,
    },
  )
  lastRenderedStudyDoc = doc
  lastRenderedStudyHref = href
  if (focused) {
    pendingFocusAnnotationId = undefined
    syncD2ReaderPosition()
    if (!verticalScroll.value && focusId) {
      schedulePaginatedFocusResnap({annotationId: focusId})
    }
  } else if (searchText?.trim()) {
    syncD2ReaderPosition()
    if (!verticalScroll.value) {
      schedulePaginatedFocusResnap({isSearch: true})
    }
  }
}

function cancelPendingClick(): void {
  if (clickTimer.value !== undefined) {
    clearTimeout(clickTimer.value)
    clickTimer.value = undefined
  }
}

function hasActiveIframeSelection(): boolean {
  const doc = getReaderContentDocument()
  return Boolean(doc?.defaultView?.getSelection()?.toString().trim())
}

function matchesElementSelector(target: EventTarget | null | undefined, selector: string): boolean {
  const el = target as {closest?: (s: string) => Element | null} | null | undefined
  return typeof el?.closest === 'function' && Boolean(el.closest(selector))
}

function attachIframeStudyListeners(): void {
  removeStudyListeners.forEach(remove => remove())
  removeStudyListeners = []
  for (const frame of Array.from(document.querySelectorAll<HTMLIFrameElement>('#iframe-wrapper iframe'))) {
    if (!frame.contentWindow) continue
    removeStudyListeners.push(
      listenForIframeStudyEvents(
        frame.contentWindow,
        frame,
        () => currentLocation.value?.href || frame.contentDocument?.baseURI || '',
        {
          onSelectionChange: info => {
            if (info) {
              cancelPendingClick()
              activeMarkPopover.value = null
            }
            selectionToolbar.value = info
          },
          onSelectionDismissed: () => {
            cancelPendingClick()
            setStudyNavigationCooldown()
            selectionToolbar.value = undefined
          },
          onMarkClick: (info: IframeMarkClickInfo) => {
            const hit = bookAnnotations.value.find(item => item.id === info.markId)
            if (hit) openMarkPopover(hit, info.rect)
          },
        },
      )
    )
  }
}

async function applyTypographyPatch(patch: EpubTypographyPatch): Promise<void> {
  Object.assign(typographyState, normalizeTypographyState({...typographyState, ...patch}))
  applyIframeStudyState()
  const committed = await externalFunctions.updateEpubTypographySettings(patch)
  Object.assign(typographyState, committed)
  applyIframeStudyState()
}

function clearIframeSelection(): void {
  cancelPendingClick()
  if (selectionToolbar.value || hasActiveIframeSelection()) {
    setStudyNavigationCooldown()
  }
  selectionToolbar.value = undefined
  const doc = getReaderContentDocument()
  doc?.defaultView?.getSelection()?.removeAllRanges()
}

function openMarkPopover(annotation: KomgaReaderAnnotationDto, rect: IframeMarkClickInfo['rect']): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  selectionToolbar.value = undefined
  activeMarkPopover.value = {annotation, rect}
}

function closeMarkPopover(): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  activeMarkPopover.value = null
}

const studyBusy = ref(false)

async function writeStudy<A>(write: () => Promise<A>): Promise<A | undefined> {
  if (studyBusy.value) return
  const generation = readerLoadGeneration
  studyBusy.value = true
  try {
    const result = await write()
    if (result == null) throw new Error('Study bridge unavailable')
    if (generation === readerLoadGeneration) return result
  } catch {
    if (generation === readerLoadGeneration) sendNotification(t('epubreader.study.save_failed'), 2200)
  } finally {
    studyBusy.value = false
  }
}

async function updateMarkPopoverStyle(patch: {color?: string; style?: AnnotationStyle}): Promise<void> {
  const current = activeMarkPopover.value
  if (!current) return
  cancelPendingClick()
  setStudyNavigationCooldown()
  const nextColor = patch.color ?? current.annotation.color ?? '#facc15'
  const nextStyle = patch.style ?? current.annotation.style ?? 'highlight'
  activeHighlightColor.value = nextColor
  activeHighlightStyle.value = nextStyle
  const nextAnnotation: KomgaReaderAnnotationDto = {
    ...current.annotation,
    color: nextColor,
    style: nextStyle,
    updatedAt: Date.now(),
  }
  const updated = await writeStudy(() => externalFunctions.upsertBookAnnotation(nextAnnotation))
  if (!updated) return
  bookAnnotations.value = updated
  const refreshed = updated.find(item => item.id === nextAnnotation.id) ?? nextAnnotation
  if (activeMarkPopover.value?.annotation.id === refreshed.id) {
    activeMarkPopover.value = {...activeMarkPopover.value, annotation: refreshed}
  }
  applyIframeStudyState()
}

function openNoteModalFromPopover(showCard: boolean): void {
  const target = activeMarkPopover.value?.annotation
  if (!target) return
  closeMarkPopover()
  editingAnnotation.value = target
  noteIsNew.value = false
  noteShowCard.value = showCard
  noteDialogOpen.value = true
}

async function copyPopoverQuote(): Promise<void> {
  const text = activeMarkPopover.value?.annotation.quoteText
  closeMarkPopover()
  if (text) await copyTextWithToast(text)
}

async function deletePopoverAnnotation(): Promise<void> {
  const target = activeMarkPopover.value?.annotation
  if (!target) return
  closeMarkPopover()
  await deleteAnnotation(target)
}

function buildAnnotationFromSelection(sel: IframeSelectionInfo): KomgaReaderAnnotationDto {
  const now = Date.now()
  return {
    id: `${bookId.value}:${sel.chapterHref}:${sel.startOffset}:${sel.endOffset}:${now}`,
    bookId: bookId.value,
    chapterHref: sel.chapterHref || normalizeChapterHref(currentLocation.value?.href || ''),
    chapterTitle: progressionTitle.value || '',
    quoteText: sel.text,
    noteText: '',
    color: activeHighlightColor.value,
    style: activeHighlightStyle.value,
    startCharacter: sel.startOffset,
    endCharacter: sel.endOffset,
    locatorJson: currentLocation.value ? JSON.stringify(currentLocation.value) : null,
    createdAt: now,
    updatedAt: now,
  }
}

async function highlightCurrentSelection(): Promise<void> {
  const sel = selectionToolbar.value
  if (!sel) return
  cancelPendingClick()
  setStudyNavigationCooldown()
  const draft = buildAnnotationFromSelection(sel)
  clearIframeSelection()
  const updated = await writeStudy(() => externalFunctions.upsertBookAnnotation(draft))
  if (!updated) return
  bookAnnotations.value = updated
  applyIframeStudyState()
  sendNotification(t('epubreader.study.highlighted'), 1800)
}

function openSelectionNoteDialog(showCard: boolean): void {
  const sel = selectionToolbar.value
  if (!sel) return
  cancelPendingClick()
  setStudyNavigationCooldown()
  const draft = buildAnnotationFromSelection(sel)
  clearIframeSelection()
  editingAnnotation.value = draft
  noteIsNew.value = true
  noteShowCard.value = showCard
  noteDialogOpen.value = true
}

function openEditNoteDialog(annotation: KomgaReaderAnnotationDto): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  clearIframeSelection()
  activeMarkPopover.value = null
  showToc.value = false
  editingAnnotation.value = annotation
  noteIsNew.value = false
  noteShowCard.value = false
  noteDialogOpen.value = true
}

async function saveNoteDialog(payload: {noteText: string, color: string, style: AnnotationStyle}): Promise<void> {
  if (!editingAnnotation.value) return
  cancelPendingClick()
  setStudyNavigationCooldown()
  activeHighlightColor.value = payload.color
  activeHighlightStyle.value = payload.style
  const editor = editingAnnotation.value
  const updated = await writeStudy(() => externalFunctions.upsertBookAnnotation({
    ...editor,
    noteText: payload.noteText,
    color: payload.color,
    style: payload.style,
    updatedAt: Date.now(),
  }))
  if (!updated || editingAnnotation.value !== editor) return
  bookAnnotations.value = updated
  noteDialogOpen.value = false
  editingAnnotation.value = null
  applyIframeStudyState()
  sendNotification(t('epubreader.study.note_saved'), 1800)
}

async function deleteAnnotation(annotation: KomgaReaderAnnotationDto): Promise<void> {
  cancelPendingClick()
  setStudyNavigationCooldown()
  const updated = await writeStudy(() => externalFunctions.deleteBookAnnotation(bookId.value, annotation.id))
  if (!updated) return
  bookAnnotations.value = updated
  if (activeMarkPopover.value?.annotation.id === annotation.id) {
    activeMarkPopover.value = null
  }
  if (editingAnnotation.value?.id === annotation.id) {
    noteDialogOpen.value = false
    editingAnnotation.value = null
  }
  applyIframeStudyState()
  sendNotification(t('epubreader.study.highlight_deleted'), 1800)
}

async function copyTextWithToast(text: string): Promise<void> {
  const ok = await externalFunctions.copyReaderText(text).catch(() => false)
  if (ok) sendNotification(t('epubreader.study.copied'), 1500)
}

async function copyCurrentSelection(): Promise<void> {
  const text = selectionToolbar.value?.text
  clearIframeSelection()
  if (text) await copyTextWithToast(text)
}

async function shareQuoteCardImage(payload: {dataUrl: string, fileName: string}): Promise<void> {
  const result = await externalFunctions.shareReaderImage(payload.dataUrl, payload.fileName)
  if (result === 'shared') sendNotification(t('epubreader.study.share_opened'), 1800)
  else if (result === 'saved') sendNotification(t('epubreader.study.image_saved'), 1800)
  else if (result === 'failed') sendNotification(t('epubreader.study.share_failed'), 1800)
}

let savingQuoteCard = false

async function saveQuoteCardImage(payload: {dataUrl: string, fileName: string}): Promise<void> {
  if (savingQuoteCard) return
  if (!payload.dataUrl) {
    sendNotification(t('epubreader.study.save_failed'), 1800)
    return
  }
  savingQuoteCard = true
  try {
    const saved = await externalFunctions.saveReaderImage(payload.dataUrl, payload.fileName)
    if (saved) sendNotification(t('epubreader.study.image_saved'), 1800)
  } catch {
    sendNotification(t('epubreader.study.save_failed'), 1800)
  } finally {
    savingQuoteCard = false
  }
}

async function exportBookMarkdown(): Promise<void> {
  const exported = await externalFunctions.exportBookAnnotationsMarkdown()
  if (!exported) return
  if (!exported.copiedToClipboard) {
    await externalFunctions.copyReaderText(exported.markdown).catch(() => false)
  }
  sendNotification(t('epubreader.study.exported_markdown', {count: exported.count}), 2400)
}

function resolveReaderResourceHref(chapterHref: string): string {
  const target = normalizeChapterHref(chapterHref)
  const matchedOrder = publicationOrderHrefs.value.find(href => normalizeChapterHref(href) === target)
  if (matchedOrder) return matchedOrder
  const matchedToc = tableOfContents.value.find(entry => normalizeChapterHref(entry.href) === target)?.href
  if (matchedToc) return matchedToc
  if (chapterHref.includes('://') || !cachedServerUrl || !target) return chapterHref
  return `${cachedServerUrl}/api/v1/books/${encodeURIComponent(bookId.value)}/resource/${target}`
}

function extractCurrentKomgaExcerpt(): string {
  const doc = getReaderContentDocument()
  const sel = doc?.defaultView?.getSelection()?.toString()
  if (sel?.trim()) return extractReadableExcerpt(sel, 64)
  const text = doc?.body?.innerText || doc?.body?.textContent || ''
  return extractReadableExcerpt(text, 64)
}

async function toggleCurrentBookmark(): Promise<void> {
  const loc = currentLocation.value
  if (!loc?.href) return
  cancelPendingClick()
  setStudyNavigationCooldown()
  const prog = typeof loc.locations?.progression === 'number' && Number.isFinite(loc.locations.progression)
    ? loc.locations.progression
    : null
  const res = await writeStudy(() => externalFunctions.toggleBookBookmark({
    chapterHref: loc.href,
    chapterTitle: progressionTitle.value || loc.title || '',
    label: progressionTitle.value || loc.title || '',
    excerpt: extractCurrentKomgaExcerpt(),
    progression: prog,
    locatorJson: JSON.stringify(loc),
    engine: 'komga',
  }))
  if (!res) return
  bookBookmarks.value = res.bookmarks
  sendNotification(
    t(res.action === 'removed' ? 'epubreader.bookmarks.removed' : 'epubreader.bookmarks.added'),
    1600,
  )
}

async function deleteBookmark(bm: KomgaReaderBookmarkDto): Promise<void> {
  cancelPendingClick()
  setStudyNavigationCooldown()
  const updated = await writeStudy(() => externalFunctions.deleteBookBookmark(bm.id))
  if (!updated) return
  bookBookmarks.value = updated
  sendNotification(t('epubreader.bookmarks.deleted'), 1600)
}

async function goToBookmark(bm: KomgaReaderBookmarkDto): Promise<void> {
  cancelPendingClick()
  setStudyNavigationCooldown()
  showToc.value = false
  showToolbars.value = false
  const targetHref = resolveReaderResourceHref(bm.chapterHref)
  if (!targetHref) {
    sendNotification(t('epubreader.bookmarks.jump_failed'), 2000)
    return
  }
  let targetLocator: Locator | undefined
  if (bm.engine === 'komga' && bm.locatorJson) {
    try {
      const parsed = JSON.parse(bm.locatorJson) as Locator
      if (parsed && typeof parsed === 'object') {
        targetLocator = {
          ...parsed,
          href: resolveReaderResourceHref(parsed.href || bm.chapterHref),
        } as Locator
      }
    } catch {
      targetLocator = undefined
    }
  }
  if (!targetLocator) {
    const prog = typeof bm.progression === 'number' && Number.isFinite(bm.progression)
      ? Math.min(1, Math.max(0, bm.progression))
      : 0
    targetLocator = {
      href: targetHref,
      locations: {progression: prog} as Locations,
    } as Locator
  }
  await jumpTo(targetLocator, targetHref)
}

async function jumpTo(locator: Locator, targetHref: string): Promise<void> {
  const origin = currentLocation.value
  const generation = readerLoadGeneration
  requestedChapterHref = targetHref
  try {
    await d2Reader.value.goTo(locator)
    if (generation === readerLoadGeneration && failedLoadGeneration !== generation && requestedChapterHref === targetHref) {
      jumpReturnTarget.value = jumpHistory.recordJump(origin, targetHref)
    }
  } catch {
    if (generation !== readerLoadGeneration || requestedChapterHref !== targetHref) return
    requestedChapterHref = undefined
    pendingFocusAnnotationId = undefined
    activeSearchHighlight.value = undefined
    sendNotification(t('epubreader.bookmarks.jump_failed'), 2000)
  }
}

function attachIframePullListeners(): void {
  removeIframePullListeners.forEach(remove => remove())
  removeIframePullListeners = []
  for (const frame of Array.from(document.querySelectorAll<HTMLIFrameElement>('#iframe-wrapper iframe'))) {
    const doc = frame.contentDocument ?? frame.contentWindow?.document
    if (!doc) continue
    const mapTouch = (touch: Touch): {x: number; y: number} => {
      const frameRect = frame.getBoundingClientRect()
      const wrapper = frame.parentElement?.parentElement
      const scale = wrapper && wrapper.offsetWidth > 0 ? wrapper.getBoundingClientRect().width / wrapper.offsetWidth : 1
      return {
        x: frameRect.left + touch.clientX * scale,
        y: frameRect.top + touch.clientY * scale,
      }
    }
    const isBlocked = (target: EventTarget | null) =>
      readerLoading.value ||
      hasAnyOverlayOrStudyUi.value ||
      hasActiveIframeSelection() ||
      document.documentElement.dataset.komeliaImeOpen === 'true' ||
      (window.visualViewport?.scale ?? 1) > 1.02 ||
      matchesElementSelector(target, '[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]')
    const onStart = (e: TouchEvent) => {
      if (activePullSource && activePullSource !== 'iframe') return
      const touch = e.changedTouches[0]
      if (!touch) return
      const pt = mapTouch(touch)
      const next = pullBookmarkRecognizer.onStart({
        x: pt.x,
        y: pt.y,
        safeTop: getSafeAreaInsets().safeTop,
        touchCount: e.touches.length,
        scrollTop: getReaderScrollElement()?.scrollTop ?? 0,
        zoomScale: window.visualViewport?.scale ?? 1,
        blocked: isBlocked(e.target),
      })
      Object.assign(pullBookmarkState, next)
      activePullSource = next.active ? 'iframe' : null
    }
    const onMove = (e: TouchEvent) => {
      if (activePullSource !== 'iframe' || !pullBookmarkState.active) return
      const touch = e.changedTouches[0]
      if (!touch) return
      if (e.touches.length !== 1 || isBlocked(null)) {
        Object.assign(pullBookmarkState, pullBookmarkRecognizer.onCancel())
        activePullSource = null
        return
      }
      const pt = mapTouch(touch)
      const next = pullBookmarkRecognizer.onMove({x: pt.x, y: pt.y, blocked: false})
      Object.assign(pullBookmarkState, next)
      if (!next.active) activePullSource = null
    }
    const onEnd = () => {
      if (activePullSource !== 'iframe') return
      activePullSource = null
      const {triggered} = pullBookmarkRecognizer.onEnd()
      Object.assign(pullBookmarkState, pullBookmarkRecognizer.getState())
      if (triggered) void toggleCurrentBookmark()
    }
    const onCancel = () => {
      if (activePullSource !== 'iframe') return
      activePullSource = null
      Object.assign(pullBookmarkState, pullBookmarkRecognizer.onCancel())
    }
    doc.addEventListener('touchstart', onStart, {passive: true})
    doc.addEventListener('touchmove', onMove, {passive: true})
    doc.addEventListener('touchend', onEnd, {passive: true})
    doc.addEventListener('touchcancel', onCancel, {passive: true})
    removeIframePullListeners.push(() => {
      doc.removeEventListener('touchstart', onStart)
      doc.removeEventListener('touchmove', onMove)
      doc.removeEventListener('touchend', onEnd)
      doc.removeEventListener('touchcancel', onCancel)
    })
  }
}

function resolveAnnotationProgression(locatorJson: string | null | undefined): number {
  if (!locatorJson) {
    return 0
  }
  try {
    const parsed = JSON.parse(locatorJson) as {locations?: {progression?: unknown}}
    const progression = parsed?.locations?.progression
    if (typeof progression === 'number' && Number.isFinite(progression)) {
      return Math.min(1, Math.max(0, progression))
    }
  } catch {
    return 0
  }
  return 0
}

function goToAnnotation(annotation: KomgaReaderAnnotationDto): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  showToc.value = false
  showToolbars.value = false
  activeMarkPopover.value = null
  activeSearchHighlight.value = undefined
  pendingFocusAnnotationId = annotation.id
  const targetHref = resolveReaderResourceHref(annotation.chapterHref)
  if (!targetHref) return
  if (normalizeChapterHref(currentLocation.value?.href || '') === normalizeChapterHref(targetHref)) {
    applyIframeStudyState()
    return
  }
  const progression = resolveAnnotationProgression(annotation.locatorJson)
  void jumpTo({
    href: targetHref,
    locations: {progression} as Locations,
  } as Locator, targetHref)
}

async function ensureSearchIndex(): Promise<void> {
  const currentId = bookId.value
  if (!currentId || (indexedBookId === currentId && indexedChapterSources.value.length > 0) || searchIndexing.value) return
  searchIndexing.value = true
  try {
    const manifest = await externalFunctions.getPublication(currentId)
    const serverUrl = await externalFunctions.getServerUrl()
    const readingOrder = Array.isArray(manifest?.readingOrder) ? manifest.readingOrder : []
    publicationOrderHrefs.value = readingOrder.map((link: any) => link?.href).filter(Boolean)
    const sources: KomgaSearchChapterSource[] = []
    for (const link of readingOrder) {
      const rawHref: string | undefined = link?.href
      if (!rawHref) continue
      const normalized = normalizeChapterHref(rawHref)
      const fetchHref = rawHref.includes('://')
        ? rawHref
        : `${serverUrl}/api/v1/books/${encodeURIComponent(currentId)}/resource/${normalized}`
      const markup = await externalFunctions.d2ReaderGetContent(fetchHref).catch(() => '')
      if (!markup) continue
      const tocMatch = tableOfContents.value.find(item => normalizeChapterHref(item.href) === normalized)
      sources.push({
        href: rawHref,
        title: tocMatch?.title || link.title || normalized,
        plainText: extractPlainTextFromXhtml(markup),
      })
    }
    if (bookId.value === currentId) {
      indexedChapterSources.value = sources
      indexedBookId = currentId
    }
  } finally {
    searchIndexing.value = false
  }
}

function goToSearchResult(result: KomgaBookSearchResult): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  showToc.value = false
  showToolbars.value = false
  activeSearchHighlight.value = result.matchText
  const targetHref = resolveReaderResourceHref(result.chapterHref)
  void jumpTo({
    href: targetHref,
    locations: {progression: 0} as Locations,
  } as Locator, targetHref)
}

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
  open: sibling => void finishReading(() => {
    cleanupReaderContentSwipeNavigation()
    d2Reader.value.stop()
    return setupState(sibling.id)
  }),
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
  cancelPendingClick()
  setStudyNavigationCooldown()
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
      open: link => {
        cancelPendingClick()
        setStudyNavigationCooldown()
        footnoteBody.value = t('epubreader.loading_book')
        footnoteTrigger.value = link
      },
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

const hasAnyOverlayOrStudyUi = computed(() =>
  Boolean(
    selectionToolbar.value ||
    activeMarkPopover.value ||
    noteDialogOpen.value ||
    showToc.value ||
    showSettings.value ||
    showHelp.value ||
    footnoteTrigger.value ||
    isOverflowMenuOpen.value,
  )
)

function isReaderNavigationBlocked(isBlockedTarget = false, hadSelectionAtGestureStart = false): boolean {
  if (readerLoading.value || studyBusy.value || leaving || failedExit.value) return true
  return shouldBlockReaderNavigation({
    studyUiOpen: hasAnyOverlayOrStudyUi.value,
    hasSelection: hasActiveIframeSelection(),
    hadSelectionAtGestureStart,
    isStudyTarget: isBlockedTarget,
    suppressUntil: getStudyNavigationSuppressUntil(),
  })
}

watch(hasAnyOverlayOrStudyUi, (active, prevActive) => {
  setStudyInteractionActive(active)
  syncSpeedTrackerPauseState()
  if (active) {
    cancelPendingClick()
  } else if (prevActive) {
    cancelPendingClick()
    setStudyNavigationCooldown()
  }
}, {immediate: true})

watch(readerLoading, () => {
  syncSpeedTrackerPauseState()
}, {immediate: true})
let readerLoadGeneration = 0
let failedLoadGeneration: number | null | undefined
let requestedChapterHref: string | undefined
const tab: Ref<string> = ref("hasToc")
watch(showToc, open => {
  if (open && tab.value === 'hasToc' && !hasToc.value) {
    tab.value = 'search'
  }
  if (open && tab.value === 'search') {
    void ensureSearchIndex()
  }
})
watch(tab, nextTab => {
  if (showToc.value && nextTab === 'search') {
    void ensureSearchIndex()
  }
})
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
const currentResourceIndex = ref(0)
const totalResourceCount = ref(0)
const notification = reactive({
  enabled: false,
  message: '',
  timeout: DEFAULT_NOTIFICATION_TIMEOUT_MS,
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

const bottomNavState = computed(() =>
  resolveBottomNavigationState({
    currentResource: currentResourceIndex.value,
    totalResources: totalResourceCount.value,
    isRtl: effectiveRtl.value,
    isLoading: readerLoading.value,
  }),
)

function syncResourceNavigationState(): void {
  const idx = d2Reader.value?.currentResource
  if (typeof idx === 'number' && Number.isFinite(idx)) {
    currentResourceIndex.value = idx
  }
  const total = d2Reader.value?.totalResources
  if (typeof total === 'number' && Number.isFinite(total)) {
    totalResourceCount.value = total
  }
}

function navigateChapterByDelta(delta: -1 | 1): void {
  cancelPendingClick()
  cancelPendingFocusResnap()
  setStudyNavigationCooldown()
  const targetIndex = currentResourceIndex.value + delta
  if (targetIndex < 0 || targetIndex >= totalResourceCount.value) {
    return
  }
  const readingOrder = Array.isArray(d2Reader.value?.readingOrder)
    ? (d2Reader.value.readingOrder as Array<{Href?: string; href?: string}>)
    : []
  const targetItem = readingOrder[targetIndex]
  const rawHref = targetItem?.Href || targetItem?.href
  if (rawHref) {
    const targetHref = resolveReaderResourceHref(rawHref)
    if (targetHref) {
      requestedChapterHref = targetHref
      void Promise.resolve(
        d2Reader.value.goTo({
          href: targetHref,
          locations: {progression: 0} as Locations,
        } as Locator),
      ).catch(error => reportContentFailure(error, readerLoadGeneration))
      return
    }
  }
  if (delta < 0) {
    d2Reader.value.previousResource()
  } else {
    d2Reader.value.nextResource()
  }
}

function executeBottomNavAction(action: BottomNavAction): void {
  if (action === 'previous_chapter') {
    navigateChapterByDelta(-1)
    return
  }
  if (action === 'next_chapter') {
    navigateChapterByDelta(1)
    return
  }
  if (action === 'previous_page') {
    void navigateBackward()
    return
  }
  void navigateForward()
}

function openTocFromBottomBar(): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  showToc.value = !showToc.value
}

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


const d2ContainerRef = ref<HTMLElement | null>(null)
const lockedD2ContainerHeight = ref<string | null>(null)
let lastStableViewportWidth = window.innerWidth
let lastStableViewportHeight = window.innerHeight
let deferredResizeAfterIme = false
const viewportGuard = createViewportGuard(syncAfterImeOrModalSettled)

function syncAfterImeOrModalSettled(): void {
  const active = noteDialogOpen.value || document.documentElement.dataset.komeliaImeOpen === 'true'
  if (!active && !viewportGuard.blocked(false, window.innerWidth, window.innerHeight)) {
    lockedD2ContainerHeight.value = null
    if (deferredResizeAfterIme) {
      deferredResizeAfterIme = false
      if (
        Math.abs(window.innerWidth - lastStableViewportWidth) > 1 ||
        Math.abs(window.innerHeight - lastStableViewportHeight) > 1
      ) {
        lastStableViewportWidth = window.innerWidth
        lastStableViewportHeight = window.innerHeight
        window.dispatchEvent(new Event('resize'))
      }
    }
  }
}

watch(noteDialogOpen, open => {
  if (open) {
    lastStableViewportWidth = window.innerWidth
    lastStableViewportHeight = window.innerHeight
    viewportGuard.hold({width: lastStableViewportWidth, height: lastStableViewportHeight})
    lockedD2ContainerHeight.value =
      d2ContainerRef.value && d2ContainerRef.value.clientHeight > 0
        ? `${d2ContainerRef.value.clientHeight}px`
        : null
  } else {
    syncAfterImeOrModalSettled()
  }
})

function guardImeViewportResize(event: Event): void {
  const imeActive = document.documentElement.dataset.komeliaImeOpen === 'true'
  if (
    viewportGuard.blocked(imeActive || noteDialogOpen.value, window.innerWidth, window.innerHeight) ||
    shouldSuppressImeViewportResize({
      imeActive,
      modalOpen: noteDialogOpen.value,
      width: window.innerWidth,
      previousWidth: lastStableViewportWidth,
    })
  ) {
    deferredResizeAfterIme = true
    event.stopImmediatePropagation()
    return
  }
  lockedD2ContainerHeight.value = null
  lastStableViewportWidth = window.innerWidth
  lastStableViewportHeight = window.innerHeight
  deferredResizeAfterIme = false
}

function handleViewportResize(): void {
  void refreshChromeAppearance().catch(() => {})
}

onBeforeUnmount(() => {
  window.removeEventListener('pagehide', disposeReaderNavigation)
  window.removeEventListener('resize', guardImeViewportResize, true)
  window.removeEventListener('resize', handleViewportResize)
  document.removeEventListener('visibilitychange', handleVisibilityChange)
  window.removeEventListener('blur', handleWindowBlur)
  window.removeEventListener('focus', handleWindowFocus)
  if (blurCheckTimer !== undefined) {
    window.clearTimeout(blurCheckTimer)
    blurCheckTimer = undefined
  }
  setStudyInteractionActive(false)
  cancelPendingClick()
  cancelPendingFocusResnap()
  if (notificationTimer !== undefined) {
    window.clearTimeout(notificationTimer)
    notificationTimer = undefined
  }
  viewportGuard.reset()
  applyImeBottomInset(0)
  disposeReaderNavigation()
  d2Reader.value.stop?.()
})

function disposeReaderNavigation(): void {
  commandLoopStopped = true
  cancelPendingClick()
  cancelPendingFocusResnap()
  setStudyInteractionActive(false)
  if (deviceStatusTimer !== undefined) {
    window.clearInterval(deviceStatusTimer)
    deviceStatusTimer = undefined
  }
  if (pageTransitionRafId !== undefined) cancelAnimationFrame(pageTransitionRafId)
  if (pageTransitionClearTimer !== undefined) window.clearTimeout(pageTransitionClearTimer)
  stopNativeExit?.()
  removeFootnoteListeners.forEach(remove => remove())
  removeFootnoteListeners = []
  removeStudyListeners.forEach(remove => remove())
  removeStudyListeners = []
  removeIframePullListeners.forEach(remove => remove())
  removeIframePullListeners = []
  activePullSource = null
  Object.assign(pullBookmarkState, pullBookmarkRecognizer.onCancel())
  siblingState.dispose()
  readerLoadGeneration++
  cleanupReaderContentSwipeNavigation()
}

// The watcher reads currentLocation, verticalScroll and page counters during registration.
watch(chapterRemainingEstimate, (estimate) => {
  if (estimate.reliable && estimate.chapterKey) {
    lastRemainingChapterKey = estimate.chapterKey
    lastRemainingMinutes = estimate.minutes
  }
}, {immediate: true})

onMounted(async () => {
  window.addEventListener('pagehide', disposeReaderNavigation)
  window.addEventListener('resize', guardImeViewportResize, true)
  window.addEventListener('resize', handleViewportResize)
  document.addEventListener('visibilitychange', handleVisibilityChange)
  window.addEventListener('blur', handleWindowBlur)
  window.addEventListener('focus', handleWindowFocus)
  syncSpeedTrackerPauseState()
  stopNativeExit = watchNativeExit({
    waitForRequest: async () => (await window.waitForReaderExit()).result,
    leave: async () => {
      if (dismissTopOverlay()) return
      await closeBook()
    },
    onError: error => console.warn('EPUB Back listener ended', error),
  })
  await Promise.all([
    refreshChromeAppearance().catch(() => {}),
    externalFunctions.getReaderImmersionState().then(state => Object.assign(immersionState, state)).catch(() => {}),
  ])
  void externalFunctions.getEpubTypographySettings().then(state => {
    Object.assign(typographyState, state)
    applyIframeStudyState()
  }).catch(() => {})
  void refreshDeviceStatus().catch(() => {})
  deviceStatusTimer = window.setInterval(() => {
    if (immersionState.statusBarEnabled) void refreshDeviceStatus().catch(() => {})
  }, 30_000)
  void (async () => {
    while (!commandLoopStopped) {
      try {
        const command = await externalFunctions.waitForReaderCommand()
        if (commandLoopStopped || !command) break
        const imeBottomDp = parseImeBottomCommand(command)
        if (imeBottomDp !== null) {
          const applied = applyImeBottomInset(imeBottomDp)
          if (applied === 0) syncAfterImeOrModalSettled()
          continue
        }
        if (command === 'page_next') {
          if (!isReaderNavigationBlocked()) void navigateForward()
        } else if (command === 'page_prev') {
          if (!isReaderNavigationBlocked()) void navigateBackward()
        }
      } catch (error) {
        console.warn('EPUB command listener ended', error)
        break
      }
    }
  })()
  try {
    const [initialBookId, externalSettings, fullscreen] = await Promise.all([
      externalFunctions.getInitialBookId(),
      externalFunctions.getReaderSettings(),
      externalFunctions.isFullscreenAvailable(),
    ])
    fullscreenIsAvailable.value = fullscreen
    Object.assign(settings, externalSettings)
    if (readerLoadGeneration === 0) await setupState(initialBookId)
  } catch (error) {
    await reportContentFailure(error, null)
  }
})

function previousBook(): void {
  if (!readerLoading.value && !leaving && !failedExit.value && !studyBusy.value) void siblingState.navigate('previous')
}

function nextBook(): void {
  if (!readerLoading.value && !leaving && !failedExit.value && !studyBusy.value) void siblingState.navigate('next')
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

let hadSelectionAtTouchStart = false
let touchGestureBlocked = false

function keyPressed(e: KeyboardEvent) {
  externalFunctions.reportReaderActivity()
  if (isOverflowMenuOpen.value) return
  if (hasAnyOverlayOrStudyUi.value) {
    if (e.key === 'Escape') {
      e.preventDefault()
      closeDialog()
    }
    return
  }
  const target = e.target as {tagName?: string; isContentEditable?: boolean} | null
  if (target && (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/i.test(target.tagName || ''))) {
    if (e.key === 'Escape') closeDialog()
    return
  }
  shortcuts.value[e.key]?.action()
}

function clickThrough(e: MouseEvent) {
  externalFunctions.reportReaderActivity()
  const blockedTarget = matchesElementSelector(
    e.target,
    '[data-reader-mark-id], [data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]',
  )
  const ownerWin = (e.target as Node | null)?.ownerDocument?.defaultView
  const eventWindowSelection = Boolean(ownerWin?.getSelection()?.toString().trim())
  if (eventWindowSelection || isReaderNavigationBlocked(blockedTarget)) {
    cancelPendingClick()
    return
  }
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

  cancelPendingClick()
  if (e.detail === 1) {
    clickTimer.value = setTimeout(() => {
      singleClick(x, y)
    }, 200)
  }
}

function touchStart(e: TouchEvent) {
  externalFunctions.reportReaderActivity()
  const touchTargetBlocked = matchesElementSelector(
    e.target,
    '[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]',
  )
  const hadSelection = hasActiveIframeSelection()
  const blocked = e.changedTouches.length !== 1 || isReaderNavigationBlocked(touchTargetBlocked, hadSelection)
  if (blocked) {
    touchCancel()
    hadSelectionAtTouchStart = hadSelection
    touchGestureBlocked = true
    return
  }
  hadSelectionAtTouchStart = false
  touchGestureBlocked = false
  const touch = e.changedTouches[0]
  swipeStart.x = touch.clientX
  swipeStart.y = touch.clientY
  swipeStart.time = e.timeStamp
  touchAxisLock = null
  isDraggingHorizontal.value = false
  dragPreviewX.value = 0
  if (activePullSource === null) {
    const imeOrZoomBlocked = document.documentElement.dataset.komeliaImeOpen === 'true' || (window.visualViewport?.scale ?? 1) > 1.02
    const nextPull = pullBookmarkRecognizer.onStart({
      x: touch.clientX,
      y: touch.clientY,
      safeTop: getSafeAreaInsets().safeTop,
      touchCount: e.touches.length,
      scrollTop: getReaderScrollElement()?.scrollTop ?? 0,
      zoomScale: window.visualViewport?.scale ?? 1,
      blocked: imeOrZoomBlocked,
    })
    Object.assign(pullBookmarkState, nextPull)
    activePullSource = nextPull.active ? 'parent' : null
  }
}

function touchMove(e: TouchEvent) {
  if (activePullSource === 'parent' && pullBookmarkState.active) {
    const touch = e.changedTouches[0]
    const imeOrZoomBlocked = document.documentElement.dataset.komeliaImeOpen === 'true' || (window.visualViewport?.scale ?? 1) > 1.02
    if (!touch || e.touches.length !== 1 || imeOrZoomBlocked || isReaderNavigationBlocked(false, hadSelectionAtTouchStart)) {
      Object.assign(pullBookmarkState, pullBookmarkRecognizer.onCancel())
      activePullSource = null
    } else {
      const nextPull = pullBookmarkRecognizer.onMove({x: touch.clientX, y: touch.clientY, blocked: false})
      Object.assign(pullBookmarkState, nextPull)
      if (!nextPull.active) activePullSource = null
      if (nextPull.active) return
    }
  }
  if (touchGestureBlocked || isReaderNavigationBlocked(false, hadSelectionAtTouchStart)) {
    isDraggingHorizontal.value = false
    dragPreviewX.value = 0
    return
  }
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
  touchGestureBlocked = false
  hadSelectionAtTouchStart = false
  if (activePullSource === 'parent') {
    activePullSource = null
    Object.assign(pullBookmarkState, pullBookmarkRecognizer.onCancel())
  }
}

function touchEnd(e: TouchEvent) {
  if (activePullSource === 'parent') {
    activePullSource = null
    const {triggered} = pullBookmarkRecognizer.onEnd()
    Object.assign(pullBookmarkState, pullBookmarkRecognizer.getState())
    if (triggered) {
      touchCancel()
      void toggleCurrentBookmark()
      return
    }
  }
  const blockedTarget = matchesElementSelector(
    e.target,
    '[data-komelia-study-ui], [data-komelia-chrome], [data-komelia-popup], [role="toolbar"], [role="dialog"], [role="menu"]',
  )
  const blocked = touchGestureBlocked || isReaderNavigationBlocked(blockedTarget, hadSelectionAtTouchStart)
  touchCancel()
  if (blocked || e.changedTouches.length !== 1) return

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
    isEnabled: () => verticalScroll.value && !isReaderNavigationBlocked(),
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
  clickTimer.value = undefined
  if (isReaderNavigationBlocked()) {
    return
  }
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
  cancelPendingFocusResnap()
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
  cancelPendingFocusResnap()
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
  chapterUnitsCache.clear()
  chapterSpeedTracker.resetBaseline()
  lastRemainingChapterKey = ''
  lastRemainingMinutes = null
  currentLocation.value = undefined
  progressWriter = new ReadingProgressWriter(progress => externalFunctions.bookUpdateProgression(currentBookId, progress))
  jumpReturnTarget.value = null
  activeSearchHighlight.value = undefined
  pendingFocusAnnotationId = undefined
  lastRenderedStudyDoc = undefined
  lastRenderedStudyHref = ''
  indexedBookId = ''
  indexedChapterSources.value = []
  searchQuery.value = ''
  selectionToolbar.value = undefined
  activeMarkPopover.value = null
  cancelPendingClick()
  cancelPendingFocusResnap()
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
  const metadata = externalFunctions.bookGet(currentBookId)
  const [loadedAnnotations, initialFocusId, loadedBookmarks, loadedBook, loadedSeries, serverUrl, privateReading] = await Promise.all([
    externalFunctions.getBookAnnotations().catch(() => []),
    externalFunctions.consumeInitialAnnotationId().catch(() => null),
    externalFunctions.getBookBookmarks().catch(() => []),
    metadata,
    metadata.then(item => externalFunctions.getOneSeries(item.seriesId)),
    externalFunctions.getServerUrl(),
    externalFunctions.isIncognito(),
  ])
  if (loadGeneration !== readerLoadGeneration) return
  bookAnnotations.value = loadedAnnotations
  bookBookmarks.value = loadedBookmarks
  pendingFocusAnnotationId = initialFocusId || undefined
  book.value = loadedBook
  series.value = loadedSeries
  incognito.value = privateReading
  cachedServerUrl = serverUrl
  const positionsUrl = new URL(`${serverUrl}/api/v1/books/${currentBookId}/positions`)
  const [progression, canUsePositions] = await Promise.all([
    externalFunctions.bookGetProgression(currentBookId),
    hasUsablePositionsService({isLocal: loadedBook.libraryId.startsWith('local-library-'), url: positionsUrl}),
  ])
  if (loadGeneration !== readerLoadGeneration) return
  let initialLocation: ReadingPosition | undefined = undefined
  if (progression != undefined) {
    initialLocation = r2ProgressionToReadingPosition(currentBookId, progression)
    requestedChapterHref = initialLocation?.href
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

  const pendingChapters = new Map<string, Promise<string>>()
  const reader = await D2Reader.load({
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
        load: url => {
          const key = url.split('#', 1)[0]
          let pending = pendingChapters.get(key)
          if (!pending) {
            pending = externalFunctions.d2ReaderGetContent(url).finally(() => pendingChapters.delete(key))
            pendingChapters.set(key, pending)
          }
          return pending
        },
        onFailure: error => {
          const requested = requestedChapterHref
          const chapterHref = requested && requested.split('#', 1)[0] === href.split('#', 1)[0] ? requested : href
          void reportContentFailure(error, loadGeneration, chapterHref)
        },
      }),
      getContentBytesLength: externalFunctions.d2ReaderGetContentBytesLength,
      updateCurrentLocation: (location: Locator) => loadGeneration === readerLoadGeneration
        ? updateCurrentLocation(location)
        : Promise.resolve(location),
      keydownFallthrough: keyPressed,
      clickThrough: clickThrough,
      resourceReady: () => handleResourceReady(loadGeneration),
      onError: error => { void reportContentFailure(error, loadGeneration) },
      positionInfo: (location: Locator) => {
        if (loadGeneration === readerLoadGeneration) updatePositionInfo(location)
      },
      chapterInfo: updateChapterInfo,
      direction: updateDirection,
    },
  })

  if (loadGeneration !== readerLoadGeneration) {
    reader.stop()
    return
  }
  d2Reader.value = reader
  fixedLayout.value = reader.publicationLayout === 'fixed'


  tocs.toc = d2Reader.value.tableOfContents
  tocs.landmarks = d2Reader.value.landmarks
  tocs.pageList = d2Reader.value.pageList
  syncResourceNavigationState()
  applyIframeStudyState()

}

function handleResourceReady(loadGeneration: number): void {
  if (loadGeneration !== readerLoadGeneration || failedLoadGeneration === loadGeneration) return
  syncResourceNavigationState()
  attachIframeStudyListeners()
  attachIframePullListeners()
  attachFootnoteListeners()
  applyIframeStudyState()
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

function updateCurrentLocation(location: Locator): Promise<Locator> {
  syncResourceNavigationState()

  if (noteDialogOpen.value || lockedD2ContainerHeight.value || deferredResizeAfterIme ||
      document.documentElement.dataset.komeliaImeOpen === 'true' || leaving || failedExit.value) {
    return Promise.resolve(location)
  }
  const progression = location.locations?.progression
  if (!incognito.value && !readerLoading.value && location.href && typeof progression === 'number' &&
      progression >= 0 && progression <= 1) {
    progressWriter?.offer(createR2Progression(location))
  }
  currentLocation.value = location
  jumpReturnTarget.value = jumpHistory.onLocationObserved(location)
  const doc = getReaderContentDocument()
  const nextHref = normalizeChapterHref(location.href || '')
  if (doc && (lastRenderedStudyDoc !== doc || lastRenderedStudyHref !== nextHref || !!pendingFocusAnnotationId)) {
    applyIframeStudyState()
  }
  externalFunctions.reportReaderActivity()
  const chapterKey = nextHref ? `${bookId.value}:${nextHref}` : ''
  if (chapterKey && doc?.body) {
    const existing = chapterUnitsCache.get(chapterKey) ?? 0
    if (existing <= 0) {
      const counted = countReadableUnits(extractReadableText(doc.body)).totalEffectiveUnits
      if (counted > 0) {
        chapterUnitsCache.set(chapterKey, counted)
        chapterUnitsVersion.value += 1
      }
    }
  }
  const metrics = resolveKomgaChapterProgress(location)
  if (metrics.reliable) {
    if (typeof document === 'undefined' || (!document.hidden && document.hasFocus())) {
      isReaderWindowFocused = true
      syncSpeedTrackerPauseState()
    }
    trackedUnitsPerMin.value = chapterSpeedTracker.observeProgress({
      chapterKey: metrics.chapterKey,
      readUnits: metrics.readUnits,
      nowMs: Date.now(),
    })
  }
  return new Promise(function (resolve, _) {
    resolve(location)
  })
}

function updatePositionInfo(location: Locator) {
  if (noteDialogOpen.value || lockedD2ContainerHeight.value || deferredResizeAfterIme) return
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
  if (locator === undefined || !tocEntry.href) return

  cancelPendingClick()
  setStudyNavigationCooldown()
  void jumpTo(locator, tocEntry.href)
  showToc.value = false
  showToolbars.value = false
}

function returnToJumpOrigin(): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
  const target = jumpHistory.consumeReturn()
  jumpReturnTarget.value = null
  if (!target) return
  const generation = readerLoadGeneration
  void Promise.resolve(d2Reader.value.goTo(target)).catch(error => reportContentFailure(error, generation))
}

function dismissJumpReturn(): void {
  cancelPendingClick()
  setStudyNavigationCooldown()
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

function dismissTopOverlay(): boolean {
  if (studyBusy.value || leaving || failedExit.value) return true
  if (noteDialogOpen.value) {
    cancelPendingClick()
    setStudyNavigationCooldown()
    noteDialogOpen.value = false
    return true
  }
  if (activeMarkPopover.value) {
    closeMarkPopover()
    return true
  }
  if (selectionToolbar.value || hasActiveIframeSelection()) {
    clearIframeSelection()
    return true
  }
  if (footnoteTrigger.value) {
    closeFootnote()
    return true
  }
  if (showHelp.value) {
    cancelPendingClick()
    setStudyNavigationCooldown()
    showHelp.value = false
    return true
  }
  if (showSettings.value) {
    cancelPendingClick()
    setStudyNavigationCooldown()
    showSettings.value = false
    return true
  }
  if (showToc.value) {
    cancelPendingClick()
    setStudyNavigationCooldown()
    showToc.value = false
    return true
  }
  return false
}

function closeDialog() {
  if (dismissTopOverlay()) return
  if (showToolbars.value) {
    cancelPendingClick()
    setStudyNavigationCooldown()
    showToolbars.value = false
    return
  }
  void closeBook()
}

type ExitAction = () => Promise<void>
let progressWriter: ReadingProgressWriter | undefined
let leaving = false
const failedExit = ref<ExitAction | null>(null)

async function finishReading(action: ExitAction, discard = false) {
  if (leaving || studyBusy.value || failedExit.value) return
  leaving = true
  try {
    if (!discard) {
      try {
        await progressWriter?.flush()
      } catch {
        failedExit.value = action
        return
      }
    }
    if (!commandLoopStopped) await action()
  } finally {
    leaving = false
  }
}

function resumeExit(discard: boolean) {
  const action = failedExit.value
  failedExit.value = null
  if (action) void finishReading(action, discard)
}

function closeBook() {
  return finishReading(async () => {
    disposeReaderNavigation()
    await externalFunctions.closeBook()
  })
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

function sendNotification(message: string, timeout: number = DEFAULT_NOTIFICATION_TIMEOUT_MS) {
  if (notificationTimer !== undefined) {
    window.clearTimeout(notificationTimer)
    notificationTimer = undefined
  }
  notification.timeout = timeout
  notification.message = message
  notification.enabled = true
  notificationTimer = window.setTimeout(() => {
    notification.enabled = false
    notificationTimer = undefined
  }, timeout)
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

.komelia-d2-container {
  height: 100vh;
  height: 100dvh;
  box-sizing: border-box;
  padding-top: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + var(--komelia-micro-header-gap, 0px));
  padding-bottom: calc(var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px)) + var(--komelia-micro-footer-gap, 0px));
}

.komelia-iframe-wrapper {
  height: 100%;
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
  padding: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 4px) 14px calc(var(--komelia-safe-bottom, env(safe-area-inset-bottom, 0px)) + 6px);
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

.komelia-selection-toolbar {
  position: fixed;
  z-index: 40;
  width: 328px;
  padding: 8px;
  border-radius: 16px;
  background: rgba(15, 23, 42, 0.94);
  color: #f8fafc;
  border: 1px solid rgba(255, 255, 255, 0.14);
  box-shadow: 0 14px 32px rgba(0, 0, 0, 0.4);
  backdrop-filter: blur(14px);
}

.komelia-selection-palette {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 4px 6px;
}

.komelia-color-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.komelia-color-swatch {
  width: 24px !important;
  height: 24px !important;
  min-width: 24px !important;
  min-height: 24px !important;
  padding: 0 !important;
  border-radius: 999px !important;
  border: 2px solid transparent;
  cursor: pointer;
}

.komelia-color-swatch.active {
  border-color: #ffffff;
  transform: scale(1.1);
}

.komelia-style-row {
  display: flex;
  gap: 2px;
  padding: 2px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.12);
}

.komelia-style-chip {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  border: 0;
  color: #e2e8f0;
  background: transparent;
  cursor: pointer;
}

.komelia-style-chip.active {
  background: #ffffff;
  color: #0f172a;
  font-weight: 600;
}

.komelia-selection-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.komelia-sel-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  height: 36px;
  padding: 0 10px;
  border-radius: 999px;
  border: 0;
  background: transparent;
  color: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
}

.komelia-sel-btn.primary {
  flex: 1;
  background: rgba(255, 255, 255, 0.1);
}

.komelia-sel-btn.icon {
  width: 36px;
  padding: 0;
}

.komelia-sel-btn:hover {
  background: rgba(255, 255, 255, 0.16);
}

.komelia-note-item {
  border: 1px solid rgba(148, 163, 184, 0.22);
}

.komelia-note-accent {
  width: 4px;
  min-height: 36px;
  border-radius: 999px;
  flex-shrink: 0;
}

.komelia-note-quote {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.komelia-note-body {
  padding: 4px 8px;
  border-radius: 6px;
  background: rgba(148, 163, 184, 0.12);
}

.komelia-search-snippet-mark {
  background: rgba(250, 204, 21, 0.55);
  color: inherit;
  border-radius: 2px;
  padding: 0 2px;
}

.komelia-drawer-tabs-window {
  height: calc(100% - 48px);
  overflow-y: auto;
}
.komelia-pull-bookmark-pill {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  z-index: 46;
  padding: 5px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  color: #f8fafc;
  background: rgba(15, 23, 42, 0.86);
  border: 1px solid rgba(255, 255, 255, 0.16);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.25);
  backdrop-filter: blur(10px);
  pointer-events: none;
  transition: transform 120ms ease-out, background-color 120ms ease-out;
}
.komelia-pull-bookmark-pill.is-armed {
  background: rgba(29, 78, 216, 0.92);
  border-color: rgba(147, 197, 253, 0.55);
}
.komelia-pull-bookmark-pill.is-reduced-motion {
  transition: none;
}
.komelia-bottom-progress-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 1 1 auto;
  min-width: 0;
  height: 40px;
  padding: 0 10px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: inherit;
  cursor: pointer;
}
.komelia-bottom-progress-btn:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: -2px;
}
</style>
<style>
.komelia-komga-toast {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  top: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 16px);
  z-index: 2600;
  max-width: min(320px, calc(100vw - 32px));
  padding: 9px 18px;
  border-radius: 999px;
  font-size: 13.5px;
  font-weight: 500;
  line-height: 1.35;
  text-align: center;
  pointer-events: none;
  writing-mode: horizontal-tb;
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
}
.komelia-komga-toast.has-toolbar {
  top: calc(var(--komelia-safe-top, env(safe-area-inset-top, 0px)) + 72px);
}
.komelia-komga-toast.is-light {
  background: rgba(15, 23, 42, 0.88);
  color: #f8fafc;
  border: 1px solid rgba(255, 255, 255, 0.14);
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.22);
}
.komelia-komga-toast.is-sepia {
  background: rgba(59, 47, 35, 0.90);
  color: #fdf8ee;
  border: 1px solid rgba(253, 248, 238, 0.16);
  box-shadow: 0 10px 28px rgba(59, 47, 35, 0.22);
}
.komelia-komga-toast.is-dark {
  background: rgba(30, 41, 59, 0.92);
  color: #f1f5f9;
  border: 1px solid rgba(148, 163, 184, 0.24);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.42);
}
.komelia-komga-toast-fade-enter-active,
.komelia-komga-toast-fade-leave-active {
  transition: opacity 180ms ease, transform 180ms ease;
}
.komelia-komga-toast-fade-enter-from,
.komelia-komga-toast-fade-leave-to {
  opacity: 0;
  transform: translate(-50%, -6px);
}
@media (prefers-reduced-motion: reduce) {
  .komelia-komga-toast-fade-enter-active,
  .komelia-komga-toast-fade-leave-active {
    transition: none;
  }
  .komelia-komga-toast-fade-enter-from,
  .komelia-komga-toast-fade-leave-to {
    transform: translateX(-50%);
  }
}
</style>

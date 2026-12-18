/**
 * @license BSD-3-Clause
 * Copyright (c) 2024, ッツ Reader Authors
 * All rights reserved.
 */

import type {ReaderSettings} from '$lib/data/store';
import type {BookData, BookmarkData} from '$lib/data/books-db';
import type {UserFont} from "$lib/data/fonts";
import {
  DEFAULT_TYPOGRAPHY_STATE,
  normalizeTypographyState,
  type EpubTypographyPatch,
  type EpubTypographyState,
} from '../../../shared/typography.mjs';

export interface NativeReaderAnnotationDto {
  id: string;
  bookId: string;
  chapterHref: string;
  chapterTitle?: string;
  quoteText: string;
  noteText?: string;
  color?: string;
  style?: 'highlight' | 'underline' | 'wavy';
  startCharacter?: number;
  endCharacter?: number;
  locatorJson?: string | null;
  createdAt?: number;
  updatedAt?: number;
}

export interface AnnotationsMarkdownExportDto {
  markdown: string;
  count: number;
  copiedToClipboard: boolean;
}

export interface NativeReaderBookmarkDto {
  id: string;
  bookId: string;
  bookTitle?: string;
  chapterHref: string;
  chapterTitle: string;
  label: string;
  excerpt: string;
  progression?: number | null;
  characterOffset?: number;
  locatorJson?: string | null;
  engine?: string;
  createdAt: number;
  updatedAt: number;
}

export interface NativeBookmarkTogglePayload {
  chapterHref: string;
  chapterTitle?: string;
  label?: string;
  excerpt?: string;
  progression?: number | null;
  characterOffset?: number;
  locatorJson?: string | null;
  engine?: string;
}

export interface NativeBookmarkToggleResponse {
  action: 'added' | 'removed' | 'noop';
  bookmark?: NativeReaderBookmarkDto | null;
  bookmarks: NativeReaderBookmarkDto[];
}

export interface ExternalFunctionsWindow extends Window {
  getCurrentBookId(): Promise<CallbackResponse<string>>;

  getLocale(): Promise<CallbackResponse<string | undefined>>;

  getBookData(): Promise<CallbackResponse<BookData>>;

  getSettings(): Promise<CallbackResponse<ReaderSettings>>;

  putSettings(settings: ReaderSettings): Promise<CallbackResponse<undefined>>;

  getBookmark(): Promise<CallbackResponse<BookmarkData | undefined>>;

  putBookmark(bookmarkData: BookmarkData): Promise<CallbackResponse<undefined>>;

  closeBook(): Promise<CallbackResponse<undefined>>

  waitForReaderExit(): Promise<CallbackResponse<boolean>>

  getAvailableFonts(): Promise<CallbackResponse<string[]>>

  saveFont(path: string): Promise<CallbackResponse<undefined>>

  openFilePickerForFonts(): Promise<CallbackResponse<string | null>>

  saveSelectedFont(name: string): Promise<CallbackResponse<UserFont>>

  getStoredFonts(): Promise<CallbackResponse<UserFont[]>>

  removeStoredFont(font: UserFont): Promise<CallbackResponse<undefined>>

  isFullscreenAvailable(): Promise<CallbackResponse<boolean>>

  isFullscreen(): Promise<CallbackResponse<boolean>>

  setFullscreen(enabled: boolean): Promise<CallbackResponse<undefined>>

  completeBook(): Promise<CallbackResponse<undefined>>

  waitForReaderCommand?(): Promise<CallbackResponse<string | null>>

  getReaderImmersionState?(): Promise<CallbackResponse<EpubImmersionState>>

  updateReaderImmersionState?(patch: EpubImmersionPatch): Promise<CallbackResponse<EpubImmersionState>>

  getDeviceStatus?(): Promise<CallbackResponse<EpubDeviceStatus>>

  reportReaderActivity?(): Promise<CallbackResponse<undefined>>

  getBookAnnotations?(): Promise<CallbackResponse<NativeReaderAnnotationDto[]>>

  consumeInitialAnnotationId?(): Promise<CallbackResponse<string | null>>

  upsertBookAnnotation?(annotation: NativeReaderAnnotationDto): Promise<CallbackResponse<NativeReaderAnnotationDto[]>>

  deleteBookAnnotation?(request: {bookId?: string; id: string}): Promise<CallbackResponse<NativeReaderAnnotationDto[]>>

  exportBookAnnotationsMarkdown?(): Promise<CallbackResponse<AnnotationsMarkdownExportDto>>

  copyReaderText?(text: string): Promise<CallbackResponse<boolean>>

  getEpubTypographySettings?(): Promise<CallbackResponse<EpubTypographyState>>

  updateEpubTypographySettings?(patch: EpubTypographyPatch): Promise<CallbackResponse<EpubTypographyState>>

  shareReaderImage?(request: {dataUrl: string; fileName?: string}): Promise<CallbackResponse<boolean>>

  saveReaderImage?(request: {dataUrl: string; fileName?: string}): Promise<CallbackResponse<boolean>>

  getBookBookmarks?(): Promise<CallbackResponse<NativeReaderBookmarkDto[]>>

  toggleBookBookmark?(payload: NativeBookmarkTogglePayload): Promise<CallbackResponse<NativeBookmarkToggleResponse>>

  deleteBookBookmark?(request: {id: string}): Promise<CallbackResponse<NativeReaderBookmarkDto[]>>
}

export interface EpubImmersionState {
  keepScreenOn: boolean;
  screenBrightness: number | null;
  statusBarEnabled: boolean;
  volumeKeysNavigation: boolean;
  pageTurnAnimation: boolean;
  supportsBrightnessControl: boolean;
  supportsKeepScreenOn: boolean;
  isMobile: boolean;
}

export interface EpubImmersionPatch {
  keepScreenOn?: boolean;
  screenBrightness?: number;
  clearScreenBrightness?: boolean;
  statusBarEnabled?: boolean;
  volumeKeysNavigation?: boolean;
  pageTurnAnimation?: boolean;
}

export interface EpubDeviceStatus {
  timeText: string;
  batteryPercent: number | null;
  isCharging: boolean;
}

interface CallbackResponse<T> {
  result: T
}

export class ExternalFunctions {
  windowFunctions = window as unknown as ExternalFunctionsWindow;

  private lastActivityReportMs = 0;

  async getCurrentBookId(): Promise<string> {
    return this.windowFunctions.getCurrentBookId().then((result) => result.result)
  }

  async getLocale(): Promise<string | undefined> {
    return this.windowFunctions.getLocale().then((result) => result.result)
  }

  async getBookData(): Promise<BookData> {
    return this.windowFunctions.getBookData().then((result) => result.result)
  }

  async getSettings(): Promise<ReaderSettings> {
    return this.windowFunctions.getSettings().then((result) => result.result)
  }

  async putSettings(settings: ReaderSettings): Promise<undefined> {
    return this.windowFunctions.putSettings(settings).then((result) => result.result)
  }

  async getBookmark(): Promise<BookmarkData | undefined> {
    return this.windowFunctions.getBookmark().then((result) => result.result)
  }

  async putBookmark(bookmarkData: BookmarkData): Promise<undefined> {
    return this.windowFunctions.putBookmark(bookmarkData).then((result) => result.result)
  }

  async closeBook(): Promise<undefined> {
    return this.windowFunctions.closeBook().then((result) => result.result)
  }

  async waitForReaderExit(): Promise<boolean> {
    return this.windowFunctions.waitForReaderExit().then((result) => result.result)
  }

  async getAvailableSystemFonts(): Promise<string[]> {
    return this.windowFunctions.getAvailableFonts().then((result) => result.result)
  }

  async saveFont(path: string): Promise<undefined> {
    return this.windowFunctions.saveFont(path).then((result) => result.result)
  }

  async openFilePickerForFonts(): Promise<string | null> {
    return this.windowFunctions.openFilePickerForFonts().then((result) => result.result)
  }

  async saveSelectedFont(name: string): Promise<UserFont> {
    return this.windowFunctions.saveSelectedFont(name).then((result) => result.result)
  }

  async getStoredFonts(): Promise<UserFont[]> {
    return this.windowFunctions.getStoredFonts().then((result) => result.result)
  }

  async removeStoredFont(font: UserFont): Promise<undefined> {
    return this.windowFunctions.removeStoredFont(font).then((result) => result.result)
  }

  async isFullscreen(): Promise<boolean> {
    return this.windowFunctions.isFullscreen().then((result) => result.result)
  }

  async waitForReaderCommand(): Promise<string | null> {
    if (typeof this.windowFunctions.waitForReaderCommand !== 'function') {
      return null;
    }
    return this.windowFunctions.waitForReaderCommand().then((result) => result.result ?? null);
  }

  async getReaderImmersionState(): Promise<EpubImmersionState> {
    if (typeof this.windowFunctions.getReaderImmersionState !== 'function') {
      return {
        keepScreenOn: false,
        screenBrightness: null,
        statusBarEnabled: true,
        volumeKeysNavigation: false,
        pageTurnAnimation: true,
        supportsBrightnessControl: false,
        supportsKeepScreenOn: false,
        isMobile: false,
      };
    }
    return this.windowFunctions.getReaderImmersionState().then((result) => result.result);
  }

  async updateReaderImmersionState(patch: EpubImmersionPatch): Promise<EpubImmersionState> {
    if (typeof this.windowFunctions.updateReaderImmersionState !== 'function') {
      return this.getReaderImmersionState();
    }
    return this.windowFunctions.updateReaderImmersionState(patch).then((result) => result.result);
  }

  async getDeviceStatus(): Promise<EpubDeviceStatus> {
    if (typeof this.windowFunctions.getDeviceStatus !== 'function') {
      const now = new Date();
      return {
        timeText: `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`,
        batteryPercent: null,
        isCharging: false,
      };
    }
    return this.windowFunctions.getDeviceStatus().then((result) => result.result);
  }

  reportReaderActivity(): void {
    if (typeof this.windowFunctions.reportReaderActivity !== 'function') return;
    const now = Date.now();
    if (now - this.lastActivityReportMs < 5000) return;
    this.lastActivityReportMs = now;
    void this.windowFunctions.reportReaderActivity().catch(() => undefined);
  }

  async getBookBookmarks(): Promise<NativeReaderBookmarkDto[]> {
    if (typeof this.windowFunctions.getBookBookmarks !== 'function') {
      return [];
    }
    return this.windowFunctions.getBookBookmarks().then((result) => result.result ?? []);
  }

  async toggleBookBookmark(payload: NativeBookmarkTogglePayload): Promise<NativeBookmarkToggleResponse | null> {
    if (typeof this.windowFunctions.toggleBookBookmark !== 'function') {
      return null;
    }
    return this.windowFunctions.toggleBookBookmark(payload).then((result) => result.result);
  }

  async deleteBookBookmark(id: string): Promise<NativeReaderBookmarkDto[]> {
    if (typeof this.windowFunctions.deleteBookBookmark !== 'function') {
      return [];
    }
    return this.windowFunctions.deleteBookBookmark({id}).then((result) => result.result ?? []);
  }

  async enterFullscreen(): Promise<undefined> {
    return this.windowFunctions.setFullscreen(true).then((result) => result.result)

  }

  async exitFullscreen(): Promise<undefined> {
    return this.windowFunctions.setFullscreen(false).then((result) => result.result)
  }

  async isFullscreenAvailable(): Promise<boolean> {
    return this.windowFunctions.isFullscreenAvailable().then((result) => result.result)
  }

  async completeBook(): Promise<undefined> {
    return this.windowFunctions.completeBook().then((result) => result.result)
  }

  hasStudyBridge(): boolean {
    return typeof this.windowFunctions.getBookAnnotations === 'function';
  }

  async getBookAnnotations(): Promise<NativeReaderAnnotationDto[] | null> {
    if (typeof this.windowFunctions.getBookAnnotations !== 'function') {
      return null;
    }
    return this.windowFunctions.getBookAnnotations().then((result) => result.result ?? []);
  }

  async consumeInitialAnnotationId(): Promise<string | null> {
    if (typeof this.windowFunctions.consumeInitialAnnotationId !== 'function') {
      return null;
    }
    return this.windowFunctions.consumeInitialAnnotationId().then((result) => result.result || null);
  }

  async upsertBookAnnotation(annotation: NativeReaderAnnotationDto): Promise<NativeReaderAnnotationDto[] | null> {
    if (typeof this.windowFunctions.upsertBookAnnotation !== 'function') {
      return null;
    }
    return this.windowFunctions.upsertBookAnnotation(annotation).then((result) => result.result ?? []);
  }

  async deleteBookAnnotation(bookId: string, id: string): Promise<NativeReaderAnnotationDto[] | null> {
    if (typeof this.windowFunctions.deleteBookAnnotation !== 'function') {
      return null;
    }
    return this.windowFunctions.deleteBookAnnotation({bookId, id}).then((result) => result.result ?? []);
  }

  async exportBookAnnotationsMarkdown(): Promise<AnnotationsMarkdownExportDto | null> {
    if (typeof this.windowFunctions.exportBookAnnotationsMarkdown !== 'function') {
      return null;
    }
    return this.windowFunctions.exportBookAnnotationsMarkdown().then((result) => result.result);
  }

  async copyReaderText(text: string): Promise<boolean> {
    if (typeof this.windowFunctions.copyReaderText === 'function') {
      try {
        const copied = await this.windowFunctions.copyReaderText(text).then((result) => Boolean(result.result));
        if (copied) return true;
      } catch {
        // Fallback to navigator clipboard
      }
    }
    if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
    return false;
  }

  async getEpubTypographySettings(): Promise<EpubTypographyState> {
    if (typeof this.windowFunctions.getEpubTypographySettings !== 'function') {
      return {...DEFAULT_TYPOGRAPHY_STATE};
    }
    return this.windowFunctions.getEpubTypographySettings()
      .then((result) => normalizeTypographyState(result.result));
  }

  async updateEpubTypographySettings(patch: EpubTypographyPatch): Promise<EpubTypographyState> {
    if (typeof this.windowFunctions.updateEpubTypographySettings !== 'function') {
      return normalizeTypographyState(patch);
    }
    return this.windowFunctions.updateEpubTypographySettings(patch)
      .then((result) => normalizeTypographyState(result.result));
  }

  async saveReaderImage(dataUrl: string, fileName = 'komelia-quote-card.png'): Promise<boolean> {
    if (!dataUrl) return false;
    if (typeof this.windowFunctions.saveReaderImage === 'function') {
      return this.windowFunctions.saveReaderImage({dataUrl, fileName}).then((result) => Boolean(result.result));
    }
    const link = document.createElement('a');
    link.href = dataUrl;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    return true;
  }

  async shareReaderImage(
    dataUrl: string,
    fileName = 'komelia-quote-card.png',
  ): Promise<'shared' | 'saved' | 'cancelled' | 'failed'> {
    if (!dataUrl) return 'failed';
    if (typeof this.windowFunctions.shareReaderImage === 'function') {
      const ok = await this.windowFunctions.shareReaderImage({dataUrl, fileName})
        .then((result) => Boolean(result.result))
        .catch(() => false);
      if (ok) return 'shared';
    }
    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function' && typeof File !== 'undefined') {
      try {
        const blob = await fetch(dataUrl).then((res) => res.blob());
        const file = new File([blob], fileName, {type: 'image/png'});
        if (typeof navigator.canShare !== 'function' || navigator.canShare({files: [file]})) {
          await navigator.share({files: [file], title: fileName.replace(/\.png$/i, '')});
          return 'shared';
        }
      } catch (err) {
        if (err instanceof Error && err.name === 'AbortError') {
          return 'cancelled';
        }
      }
    }
    const saved = await this.saveReaderImage(dataUrl, fileName).catch(() => false);
    return saved ? 'saved' : 'failed';
  }
}

export const externalFunctions = new ExternalFunctions()

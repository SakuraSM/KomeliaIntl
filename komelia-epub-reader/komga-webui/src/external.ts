import {BookDto} from "@/types/komga-books";
import {R2Progression} from "@/types/readium";
import {SeriesDto} from "@/types/komga-series";
import {ReadListDto} from "@/types/komga-readlists";
import {RequestConfig} from "@d-i-t-a/reader/dist/types/navigator/IFrameNavigator";
import {EpubReaderSettings} from "@/types/epub-reader-settings";
import {
    DEFAULT_TYPOGRAPHY_STATE,
    normalizeTypographyState,
    type EpubTypographyPatch,
    type EpubTypographyState,
} from "../../shared/typography.mjs";
import type {AnnotationStyle} from "../../shared/annotation-utils.mjs";

export interface KomgaReaderAnnotationDto {
    id: string
    bookId: string
    chapterHref: string
    chapterTitle: string
    quoteText: string
    noteText: string
    color: string
    style: AnnotationStyle
    startCharacter: number
    endCharacter: number
    locatorJson?: string | null
    createdAt: number
    updatedAt: number
}

export interface KomgaAnnotationUpsertPayload {
    id: string
    bookId?: string
    chapterHref: string
    chapterTitle?: string
    quoteText: string
    noteText?: string
    color?: string
    style?: AnnotationStyle
    startCharacter?: number
    endCharacter?: number
    locatorJson?: string | null
    createdAt?: number
    updatedAt?: number
}

export interface KomgaAnnotationsMarkdownExport {
    markdown: string
    count: number
    copiedToClipboard: boolean
}

export interface KomgaReaderBookmarkDto {
    id: string
    bookId: string
    bookTitle?: string
    chapterHref: string
    chapterTitle: string
    label: string
    excerpt: string
    progression?: number | null
    characterOffset?: number
    locatorJson?: string | null
    engine?: string
    createdAt: number
    updatedAt: number
}

export interface KomgaBookmarkTogglePayload {
    chapterHref: string
    chapterTitle?: string
    label?: string
    excerpt?: string
    progression?: number | null
    characterOffset?: number
    locatorJson?: string | null
    engine?: string
}

export interface KomgaBookmarkToggleResponse {
    action: 'added' | 'removed' | 'noop'
    bookmark?: KomgaReaderBookmarkDto | null
    bookmarks: KomgaReaderBookmarkDto[]
}

declare global {
    interface Window {
        resourceBaseUrl: string,

        bookId: () => Promise<CallbackResponse<string>>
        incognito: () => Promise<CallbackResponse<boolean>>
        bookGet: (bookId: string) => Promise<CallbackResponse<BookDto>>
        bookGetProgression: (bookId: string) => Promise<CallbackResponse<R2Progression | undefined>>
        bookUpdateProgression: (type: {
            bookId: string,
            progression: R2Progression
        }) => Promise<CallbackResponse<undefined>>
        bookGetBookSiblingNext: (bookId: string) => Promise<CallbackResponse<BookDto | null>>
        bookGetBookSiblingPrevious: (bookId: string) => Promise<CallbackResponse<BookDto | null>>
        getOneSeries: (seriesId: string) => Promise<CallbackResponse<SeriesDto>>

        readListGetOne: (readListId: string) => Promise<CallbackResponse<ReadListDto>>
        // readListGetBookSiblingNext: (readListId: string, bookId: string) => Promise<BookDto>
        // readListGetBookSiblingPrevious: (readListId: string, bookId: string) => Promise<BookDto>

        d2ReaderGetContent: (href: string) => Promise<CallbackResponse<string | null>>;
        d2ReaderGetContentBytesLength: (href: string) => Promise<CallbackResponse<number>>;

        getReaderSettings: () => Promise<CallbackResponse<EpubReaderSettings>>;
        setReaderSettings: (settings: EpubReaderSettings) => Promise<CallbackResponse<undefined>>;

        waitForReaderExit: () => Promise<CallbackResponse<boolean>>;
        closeBook: () => Promise<CallbackResponse<undefined>>;

        getPublication: (bookId: string) => Promise<CallbackResponse<any>>
        externalFetch: (href: string) => Promise<CallbackResponse<string>>;
        originalFetch: (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>;

        getServerUrl: () => Promise<CallbackResponse<string>>
        getSettings: () => Promise<CallbackResponse<EpubReaderSettings>>
        saveSettings: (settings: EpubReaderSettings) => Promise<CallbackResponse<undefined>>

        isFullscreenAvailable: () => Promise<CallbackResponse<boolean>>
        toggleFullscreen: () => Promise<CallbackResponse<undefined>>
        readerContentLoading: (load: ReaderContentLoad) => Promise<CallbackResponse<undefined>>
        readerContentReady: (load: ReaderContentLoad) => Promise<CallbackResponse<undefined>>
        readerContentFailed: (load: ReaderContentLoad) => Promise<CallbackResponse<undefined>>

        waitForReaderCommand?: () => Promise<CallbackResponse<string | null>>
        getReaderImmersionState?: () => Promise<CallbackResponse<EpubImmersionState>>
        updateReaderImmersionState?: (patch: EpubImmersionPatch) => Promise<CallbackResponse<EpubImmersionState>>
        getDeviceStatus?: () => Promise<CallbackResponse<EpubDeviceStatus>>
        reportReaderActivity?: () => Promise<CallbackResponse<undefined>>
        getBookAnnotations?: () => Promise<CallbackResponse<KomgaReaderAnnotationDto[]>>
        consumeInitialAnnotationId?: () => Promise<CallbackResponse<string | null>>
        upsertBookAnnotation?: (annotation: KomgaAnnotationUpsertPayload) => Promise<CallbackResponse<KomgaReaderAnnotationDto[]>>
        deleteBookAnnotation?: (request: {bookId?: string, id: string}) => Promise<CallbackResponse<KomgaReaderAnnotationDto[]>>
        exportBookAnnotationsMarkdown?: () => Promise<CallbackResponse<KomgaAnnotationsMarkdownExport>>
        copyReaderText?: (text: string) => Promise<CallbackResponse<boolean>>
        getEpubTypographySettings?: () => Promise<CallbackResponse<EpubTypographyState>>
        updateEpubTypographySettings?: (patch: EpubTypographyPatch) => Promise<CallbackResponse<EpubTypographyState>>
        shareReaderImage?: (request: {dataUrl: string, fileName?: string}) => Promise<CallbackResponse<boolean>>
        saveReaderImage?: (request: {dataUrl: string, fileName?: string}) => Promise<CallbackResponse<boolean>>
        getBookBookmarks?: () => Promise<CallbackResponse<KomgaReaderBookmarkDto[]>>
        toggleBookBookmark?: (payload: KomgaBookmarkTogglePayload) => Promise<CallbackResponse<KomgaBookmarkToggleResponse>>
        deleteBookBookmark?: (request: {id: string}) => Promise<CallbackResponse<KomgaReaderBookmarkDto[]>>
    }
}

export interface EpubImmersionState {
    keepScreenOn: boolean
    screenBrightness: number | null
    statusBarEnabled: boolean
    volumeKeysNavigation: boolean
    pageTurnAnimation: boolean
    supportsBrightnessControl: boolean
    supportsKeepScreenOn: boolean
    isMobile: boolean
}

export interface EpubImmersionPatch {
    keepScreenOn?: boolean
    screenBrightness?: number
    clearScreenBrightness?: boolean
    statusBarEnabled?: boolean
    volumeKeysNavigation?: boolean
    pageTurnAnimation?: boolean
}

export interface EpubDeviceStatus {
    timeText: string
    batteryPercent: number | null
    isCharging: boolean
}

export interface ReaderContentLoad {
    generation: number | null
    bookId?: string
    chapterHref?: string
}

export interface CallbackResponse<T> {
    result: T
}

export default class ExternalFunctions {
    private lastActivityReportMs = 0

    async getInitialBookId(): Promise<string> {
        return this.callbackResult(window.bookId())
    }

    async isIncognito(): Promise<boolean> {
        return this.callbackResult(window.incognito())
    }

    async bookGet(bookId: string): Promise<BookDto> {
        return this.callbackResult(window.bookGet(bookId))
    }

    async bookGetProgression(bookId: string): Promise<R2Progression | undefined> {
        return this.callbackResult(window.bookGetProgression(bookId))
    }

    async bookUpdateProgression(bookId: string, progression: R2Progression): Promise<undefined> {
        return this.callbackResult(window.bookUpdateProgression({bookId: bookId, progression: progression}))
    }

    async bookGetBookSiblingNext(bookId: string): Promise<BookDto | null> {
        return this.callbackResult(window.bookGetBookSiblingNext(bookId))
    }

    async bookGetBookSiblingPrevious(bookId: string): Promise<BookDto | null> {
        return this.callbackResult(window.bookGetBookSiblingPrevious(bookId))
    }

    async getOneSeries(seriesId: string): Promise<SeriesDto> {
        return this.callbackResult(window.getOneSeries(seriesId))
    }

    async readListGetOne(readListId: string): Promise<ReadListDto> {
        return this.callbackResult(window.readListGetOne(readListId))
    }

    async d2ReaderGetContent(href: string): Promise<string> {
        return window.d2ReaderGetContent(href)
            .then((value) => value.result ?? (undefined as unknown as string))
    }

    async d2ReaderGetContentBytesLength(href: string, _requestConfig?: RequestConfig): Promise<number> {
        return window.d2ReaderGetContentBytesLength(href).then((value) => value.result)
    }

    async closeBook(): Promise<undefined> {
        return window.closeBook().then((value) => value.result)
    }

    async getReaderSettings(): Promise<EpubReaderSettings> {
        return window.getSettings().then((value) => value.result)
    }

    async saveReaderSettings(settings: EpubReaderSettings): Promise<undefined> {
        return window.saveSettings(settings).then((value) => value.result)
    }

    async externalFetch(href: string, _requestConfig?: RequestConfig): Promise<number> {
        return this.callbackResult(window.d2ReaderGetContentBytesLength(href))
    }

    async getPublication(bookId: string): Promise<any> {
        return window.getPublication(bookId).then((value) => value.result)
    }

    async getServerUrl(): Promise<string> {
        return window.getServerUrl().then((value) => value.result)
    }

    async isFullscreenAvailable(): Promise<boolean> {
        return window.isFullscreenAvailable().then((value) => value.result)
    }

    async toggleFullscreen(): Promise<undefined> {
        return window.toggleFullscreen().then((value) => value.result)
    }

    async readerContentLoading(load: ReaderContentLoad): Promise<undefined> {
        return this.callbackResult(window.readerContentLoading(load))
    }

    async readerContentReady(load: ReaderContentLoad): Promise<undefined> {
        return this.callbackResult(window.readerContentReady(load))
    }

    async readerContentFailed(load: ReaderContentLoad): Promise<undefined> {
        return this.callbackResult(window.readerContentFailed(load))
    }

    async waitForReaderCommand(): Promise<string | null> {
        if (typeof window.waitForReaderCommand !== 'function') return null
        return this.callbackResult(window.waitForReaderCommand())
    }

    async getReaderImmersionState(): Promise<EpubImmersionState> {
        if (typeof window.getReaderImmersionState !== 'function') {
            return {
                keepScreenOn: false,
                screenBrightness: null,
                statusBarEnabled: true,
                volumeKeysNavigation: false,
                pageTurnAnimation: true,
                supportsBrightnessControl: false,
                supportsKeepScreenOn: false,
                isMobile: false,
            }
        }
        return this.callbackResult(window.getReaderImmersionState())
    }

    async updateReaderImmersionState(patch: EpubImmersionPatch): Promise<EpubImmersionState> {
        if (typeof window.updateReaderImmersionState !== 'function') {
            return this.getReaderImmersionState()
        }
        return this.callbackResult(window.updateReaderImmersionState(patch))
    }

    async getDeviceStatus(): Promise<EpubDeviceStatus> {
        if (typeof window.getDeviceStatus !== 'function') {
            const now = new Date()
            return {
                timeText: `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`,
                batteryPercent: null,
                isCharging: false,
            }
        }
        return this.callbackResult(window.getDeviceStatus())
    }

    reportReaderActivity(): void {
        if (typeof window.reportReaderActivity !== 'function') return
        const now = Date.now()
        if (now - this.lastActivityReportMs < 5000) return
        this.lastActivityReportMs = now
        void window.reportReaderActivity().catch(() => undefined)
    }

    async getBookBookmarks(): Promise<KomgaReaderBookmarkDto[]> {
        if (typeof window.getBookBookmarks !== 'function') return []
        return this.callbackResult(window.getBookBookmarks()).then(list => list ?? [])
    }

    async toggleBookBookmark(payload: KomgaBookmarkTogglePayload): Promise<KomgaBookmarkToggleResponse | null> {
        if (typeof window.toggleBookBookmark !== 'function') return null
        return this.callbackResult(window.toggleBookBookmark(payload))
    }

    async deleteBookBookmark(id: string): Promise<KomgaReaderBookmarkDto[]> {
        if (typeof window.deleteBookBookmark !== 'function') throw new Error('Study bridge unavailable')
        return this.callbackResult(window.deleteBookBookmark({id})).then(list => list ?? [])
    }

    async getBookAnnotations(): Promise<KomgaReaderAnnotationDto[]> {
        if (typeof window.getBookAnnotations !== 'function') return []
        return this.callbackResult(window.getBookAnnotations()).then(list => list ?? [])
    }

    async consumeInitialAnnotationId(): Promise<string | null> {
        if (typeof window.consumeInitialAnnotationId !== 'function') return null
        return this.callbackResult(window.consumeInitialAnnotationId()).then(value => value || null)
    }

    async upsertBookAnnotation(annotation: KomgaAnnotationUpsertPayload): Promise<KomgaReaderAnnotationDto[]> {
        if (typeof window.upsertBookAnnotation !== 'function') throw new Error('Study bridge unavailable')
        return this.callbackResult(window.upsertBookAnnotation(annotation)).then(list => list ?? [])
    }

    async deleteBookAnnotation(bookId: string, id: string): Promise<KomgaReaderAnnotationDto[]> {
        if (typeof window.deleteBookAnnotation !== 'function') throw new Error('Study bridge unavailable')
        return this.callbackResult(window.deleteBookAnnotation({bookId, id})).then(list => list ?? [])
    }

    async exportBookAnnotationsMarkdown(): Promise<KomgaAnnotationsMarkdownExport | null> {
        if (typeof window.exportBookAnnotationsMarkdown !== 'function') return null
        return this.callbackResult(window.exportBookAnnotationsMarkdown())
    }

    async copyReaderText(text: string): Promise<boolean> {
        if (typeof window.copyReaderText === 'function') {
            try {
                const ok = await this.callbackResult(window.copyReaderText(text))
                if (ok) return true
            } catch {
                // Fallback to navigator.clipboard
            }
        }
        if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
            await navigator.clipboard.writeText(text)
            return true
        }
        return false
    }

    async getEpubTypographySettings(): Promise<EpubTypographyState> {
        if (typeof window.getEpubTypographySettings !== 'function') {
            return {...DEFAULT_TYPOGRAPHY_STATE}
        }
        return this.callbackResult(window.getEpubTypographySettings())
            .then(state => normalizeTypographyState(state))
    }

    async updateEpubTypographySettings(patch: EpubTypographyPatch): Promise<EpubTypographyState> {
        if (typeof window.updateEpubTypographySettings !== 'function') {
            return normalizeTypographyState(patch)
        }
        return this.callbackResult(window.updateEpubTypographySettings(patch))
            .then(state => normalizeTypographyState(state))
    }

    async saveReaderImage(dataUrl: string, fileName = 'komelia-quote-card.png'): Promise<boolean> {
        if (!dataUrl) return false
        if (typeof window.saveReaderImage === 'function') {
            return this.callbackResult(window.saveReaderImage({dataUrl, fileName})).then(Boolean)
        }
        const link = document.createElement('a')
        link.href = dataUrl
        link.download = fileName
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        return true
    }

    async shareReaderImage(
        dataUrl: string,
        fileName = 'komelia-quote-card.png',
    ): Promise<'shared' | 'saved' | 'cancelled' | 'failed'> {
        if (!dataUrl) return 'failed'
        if (typeof window.shareReaderImage === 'function') {
            const ok = await this.callbackResult(window.shareReaderImage({dataUrl, fileName}))
                .then(Boolean)
                .catch(() => false)
            if (ok) return 'shared'
        }
        if (typeof navigator !== 'undefined' && typeof navigator.share === 'function' && typeof File !== 'undefined') {
            try {
                const blob = await fetch(dataUrl).then(res => res.blob())
                const file = new File([blob], fileName, {type: 'image/png'})
                if (typeof navigator.canShare !== 'function' || navigator.canShare({files: [file]})) {
                    await navigator.share({files: [file], title: fileName.replace(/\.png$/i, '')})
                    return 'shared'
                }
            } catch (err) {
                if (err instanceof Error && err.name === 'AbortError') {
                    return 'cancelled'
                }
            }
        }
        const saved = await this.saveReaderImage(dataUrl, fileName).catch(() => false)
        return saved ? 'saved' : 'failed'
    }

    async callbackResult<T>(promise: Promise<CallbackResponse<T>>): Promise<T> {
        return promise
            .then((value) => value.result)
    }
}

window.originalFetch = window.fetch
window.fetch = function (resource, init) {
    init = Object.assign({}, init)
    if (typeof resource == 'string') {
        return window.externalFetch(resource).then((value) => new Response(value.result))
    } else {
        return window.originalFetch(resource, init)
    }
}

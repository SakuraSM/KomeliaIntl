package snd.komelia.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import snd.komelia.AppNotifications
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.komga.api.KomgaSeriesApi
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.ui.common.menus.BookMenuActions
import snd.komelia.ui.common.menus.SeriesMenuActions
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komelia.offline.local.LocalLibraryManager
import snd.komelia.komga.api.model.KomeliaSeries
import snd.komelia.ui.LoadState
import snd.komelia.ui.home.bookHomeComparator
import snd.komelia.ui.home.localBookSearch
import snd.komelia.ui.home.localSeriesSearch
import snd.komelia.ui.home.seriesHomeComparator
import snd.komga.client.book.KomgaBookSearch
import snd.komga.client.common.KomgaPageRequest
import snd.komga.client.common.KomgaSort
import snd.komga.client.common.Page
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.library.KomgaLibrary
import snd.komga.client.series.KomgaSeriesSearch

private val logger = KotlinLogging.logger { }

class SearchViewModel(
    private val seriesApi: KomgaSeriesApi,
    private val bookApi: KomgaBookApi,
    private val offlineSeriesApi: KomgaSeriesApi?,
    private val offlineBookApi: KomgaBookApi?,
    private val localLibraryManager: LocalLibraryManager?,
    private val appNotifications: AppNotifications,
    private val taskEmitter: OfflineTaskEmitter? = null,
) : StateScreenModel<LoadState<Unit>>(LoadState.Uninitialized) {

    var seriesResults by mutableStateOf<List<KomeliaSeries>>(emptyList())
        private set
    var seriesCurrentPage by mutableStateOf(1)
        private set
    var seriesTotalPages by mutableStateOf(1)
        private set
    var seriesCoverage by mutableStateOf(SearchCoverage.COMPLETE)
        private set

    var bookResults by mutableStateOf<List<KomeliaBook>>(emptyList())
        private set
    var bookCurrentPage by mutableStateOf(1)
        private set
    var bookTotalPages by mutableStateOf(1)
        private set
    var bookCoverage by mutableStateOf(SearchCoverage.COMPLETE)
        private set

    private var queryText by mutableStateOf("")
    var query: String
        get() = queryText
        set(value) {
            if (queryText == value) return
            queryText = value
            if (initialized) requestPages(1, 1, debounceInput = value.isNotBlank())
        }

    private var initialized = false
    private var requestGeneration = 0L
    private var activeRequest: Job? = null
    private var displayedQuery: String? = null

    fun initialize(initialQuery: String?) {
        if (initialized) return
        queryText = initialQuery ?: queryText
        initialized = true
        reload()
    }

    fun reload() = requestPages(1, 1)

    fun bookMenuActions(): BookMenuActions = BookMenuActions(bookApi, appNotifications, screenModelScope, taskEmitter,
        localLibraryManager, onReadProgressChanged = { reload() })

    fun seriesMenuActions(): SeriesMenuActions = SeriesMenuActions(seriesApi, appNotifications, taskEmitter, screenModelScope)

    fun onSeriesPageChange(pageNumber: Int) = requestPages(pageNumber, null)

    fun onBookPageChange(pageNumber: Int) = requestPages(null, pageNumber)

    private fun requestPages(seriesPage: Int?, bookPage: Int?, debounceInput: Boolean = false) {
        val term = queryText
        val generation = ++requestGeneration
        activeRequest?.cancel()
        // Page controls still on screen during debounce belong to the previous query.
        val newQuery = term != displayedQuery
        val seriesNumber = if (newQuery) 1 else seriesPage
        val bookNumber = if (newQuery) 1 else bookPage
        activeRequest = screenModelScope.launch {
            if (debounceInput) delay(500)
            mutableState.value = LoadState.Loading
            try {
                val libraries = localLibraryIds()
                coroutineScope {
                    val series = seriesNumber?.let { async { fetchSeriesPage(term, it, libraries) } }
                    val books = bookNumber?.let { async { fetchBookPage(term, it, libraries) } }
                    val seriesResult = series?.await()
                    val bookResult = books?.await()
                    if (generation == requestGeneration) {
                        seriesResult?.let(::applySeriesPage)
                        bookResult?.let(::applyBookPage)
                        displayedQuery = term
                        mutableState.value = LoadState.Success(Unit)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (generation == requestGeneration) {
                    mutableState.value = LoadState.Error(error)
                    appNotifications.addErrorNotification(error)
                }
            }
        }
    }

    private suspend fun fetchSeriesPage(
        term: String,
        pageNumber: Int,
        localLibraryIds: Result<List<KomgaLibraryId>>,
    ): SearchLoadResult<KomeliaSeries> {
        val sort = KomgaSort.KomgaSeriesSort.byLastModifiedDateDesc()
        val pageRequest = searchPageRequest(pageNumber, sort)
        val search = KomgaSeriesSearch(fullTextSearch = term)
        val localSearch = localLibraryIds.getOrNull()?.let { localSeriesSearch(search, it) }
        return loadUnifiedSearchPage(
            pageNumber = pageNumber,
            idOf = { it.id },
            comparator = requireNotNull(seriesHomeComparator(sort)),
            remoteLoad = { seriesApi.getSeriesList(search, pageRequest).toSearchSourcePage() },
            localLoad = when {
                offlineSeriesApi == null -> null
                localLibraryIds.isFailure -> {
                    val exception = requireNotNull(localLibraryIds.exceptionOrNull())
                    suspend { throw exception }
                }

                localSearch == null -> null
                else -> suspend { offlineSeriesApi.getSeriesList(localSearch, pageRequest).toSearchSourcePage() }
            },
            offlineFallback = offlineSeriesApi?.let { api ->
                suspend { api.getSeriesList(search, pageRequest).toSearchSourcePage() }
            },
        )
    }

    private suspend fun fetchBookPage(
        term: String,
        pageNumber: Int,
        localLibraryIds: Result<List<KomgaLibraryId>>,
    ): SearchLoadResult<KomeliaBook> {
        val sort = KomgaSort.KomgaBooksSort.byLastModifiedDateDesc()
        val pageRequest = searchPageRequest(pageNumber, sort)
        val search = KomgaBookSearch(fullTextSearch = term)
        val localSearch = localLibraryIds.getOrNull()?.let { localBookSearch(search, it) }
        return loadUnifiedSearchPage(
            pageNumber = pageNumber,
            idOf = { it.id },
            comparator = requireNotNull(bookHomeComparator(sort)),
            remoteLoad = { bookApi.getBookList(search, pageRequest).toSearchSourcePage() },
            localLoad = when {
                offlineBookApi == null -> null
                localLibraryIds.isFailure -> {
                    val exception = requireNotNull(localLibraryIds.exceptionOrNull())
                    suspend { throw exception }
                }

                localSearch == null -> null
                else -> suspend { offlineBookApi.getBookList(localSearch, pageRequest).toSearchSourcePage() }
            },
            offlineFallback = offlineBookApi?.let { api ->
                suspend { api.getBookList(search, pageRequest).toSearchSourcePage() }
            },
        )
    }

    private fun applySeriesPage(result: SearchLoadResult<KomeliaSeries>) {
        seriesResults = result.page.content
        seriesCurrentPage = result.page.currentPage
        seriesTotalPages = result.page.totalPages
        seriesCoverage = result.coverage
    }

    private fun applyBookPage(result: SearchLoadResult<KomeliaBook>) {
        bookResults = result.page.content
        bookCurrentPage = result.page.currentPage
        bookTotalPages = result.page.totalPages
        bookCoverage = result.coverage
    }

    private suspend fun localLibraryIds(): Result<List<KomgaLibraryId>> = runCatching {
        localLibraryManager?.getLibraries()?.map { it.id }.orEmpty()
    }.onFailure { logger.catching(it) }

    enum class SearchResultsTab {
        SERIES,
        BOOKS,
    }
}

private fun searchPageRequest(pageNumber: Int, sort: KomgaSort): KomgaPageRequest = KomgaPageRequest(
    pageIndex = 0,
    size = searchFetchSize(pageNumber),
    sort = sort,
)

private fun <T> Page<T>.toSearchSourcePage(): SearchSourcePage<T> = SearchSourcePage(
    content = content,
    totalElements = totalElements,
)

internal suspend fun <T, K> loadUnifiedSearchPage(
    pageNumber: Int,
    idOf: (T) -> K,
    comparator: Comparator<T>,
    remoteLoad: suspend () -> SearchSourcePage<T>,
    localLoad: (suspend () -> SearchSourcePage<T>)?,
    offlineFallback: (suspend () -> SearchSourcePage<T>)?,
): SearchLoadResult<T> = coroutineScope {
    val remote = async { runCatching { remoteLoad() }.onFailure { logger.catching(it) } }
    val local = async {
        localLoad?.let { runCatching { it() }.onFailure { exception -> logger.catching(exception) } }
            ?: Result.success(SearchSourcePage(emptyList(), 0))
    }
    val remoteResult = remote.await()
    val localResult = local.await()

    if (remoteResult.isSuccess) {
        return@coroutineScope SearchLoadResult(
            page = mergeSearchPages(
                remote = remoteResult.getOrThrow(),
                local = localResult.getOrDefault(SearchSourcePage(emptyList(), 0)),
                pageNumber = pageNumber,
                idOf = idOf,
                comparator = comparator,
            ),
            coverage = if (localResult.isSuccess) SearchCoverage.COMPLETE else SearchCoverage.REMOTE_ONLY,
        )
    }

    val fallback = offlineFallback
        ?: throw requireNotNull(remoteResult.exceptionOrNull())
    val offlineResult = runCatching { fallback() }.onFailure { logger.catching(it) }
    SearchLoadResult(
        page = mergeSearchPages(
            remote = SearchSourcePage(emptyList(), 0),
            local = offlineResult.getOrElse { throw requireNotNull(remoteResult.exceptionOrNull()) },
            pageNumber = pageNumber,
            idOf = idOf,
            comparator = comparator,
        ),
        coverage = SearchCoverage.OFFLINE_ONLY,
    )
}

data class SearchResults(
    val series: List<KomeliaSeries>,
    val books: List<KomeliaBook>,
)
